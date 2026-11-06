package kr.co.ticketon.payment.service;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.payment.dto.*;
import kr.co.ticketon.payment.entity.Payment;
import kr.co.ticketon.payment.entity.PaymentStatus;
import kr.co.ticketon.payment.repository.PaymentRepository;
import kr.co.ticketon.ticket.service.TicketService;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository paymentRepository;
    private final BookingPort bookingPort;
    private final TicketService ticketService;
    private final PortOneV1Client portOneClient;

    /**
     * 1단계: 결제 준비
     * 금액은 클라이언트 값이 아니라 서버에서 계산한다.
     */
    @Transactional
    public PaymentResponse create(Long memberId, PaymentCreateRequest req) {

        BigDecimal amount = bookingPort.preparePaymentAmount(
                req.bookingId(),
                memberId,
                req.memberCouponId(),
                req.requestedPoints()
        );

        // 기존 READY 결제가 있으면 재사용
        var existingReady = paymentRepository.findFirstByBookingIdAndStatusOrderByIdDesc(
                req.bookingId(),
                PaymentStatus.READY
        );

        if (existingReady.isPresent()) {
            Payment payment = existingReady.get();

            if (payment.getAmount().compareTo(amount) == 0) {
                return PaymentResponse.from(payment);
            }

            // 포인트·쿠폰 적용 변경으로 금액이 달라졌으면 이전 결제 시도를 종료하고
            // 새 금액으로 결제를 준비한다. 특히 포인트 전액 결제는 금액이 0원이 된다.
            payment.markCancelled();
        }

        String orderId = "ORDER-" + UUID.randomUUID().toString().replace("-", "");

        Payment payment = paymentRepository.save(
                Payment.ready(
                        req.bookingId(),
                        amount,
                        orderId,
                        null,
                        req.paymentMethod()
                )
        );

        return PaymentResponse.from(payment);
    }

    /**
     * 결제 화면용 예매 요약
     */
    @Transactional(readOnly = true)
    public PaymentSummaryResponse getSummary(Long memberId, Long bookingId) {
        return bookingPort.getPaymentSummary(bookingId, memberId);
    }

    /**
     * 2단계: 결제 승인 → PAID → 예매 확정 → 티켓 발급
     *
     * 포트원에서 이미 승인(paid)된 "우리 주문"인데 서버가 확정하지 못하면 반드시 PG 결제를 취소한다.
     * 다른 주문의 imp_uid 로 남의 결제를 취소하지 못하도록, merchant_uid 가 우리 주문과 같을 때만 취소한다.
     */
    @Transactional
    public PaymentResponse confirm(
            Long memberId,
            Long paymentId,
            PaymentConfirmRequest req
    ) {

        Payment payment = paymentRepository.findByIdWithLock(paymentId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PAYMENT_NOT_FOUND));

        if (!bookingPort.isOwner(payment.getBookingId(), memberId)) {
            throw new BusinessException(ErrorCode.PAYMENT_NOT_FOUND);
        }

        // 같은 paymentKey 의 재요청(새로고침·재시도)은 PG 를 다시 호출하지 않고 기존 결과를 돌려준다.
        if (payment.getStatus() == PaymentStatus.PAID) {
            if (req.paymentKey().equals(payment.getPaymentKey())) {
                return PaymentResponse.from(payment);
            }

            throw new BusinessException(ErrorCode.PAYMENT_ALREADY_PAID);
        }

        if (payment.getStatus() != PaymentStatus.READY) {
            throw new BusinessException(ErrorCode.INVALID_PAYMENT_STATUS);
        }

        boolean pointsOnly = payment.getAmount().signum() == 0;

        if (pointsOnly) {

            if (req.amount().signum() != 0
                    || !("POINTS-" + paymentId).equals(req.paymentKey())) {
                return fail(payment, "포인트 전액 결제 정보가 일치하지 않습니다.");
            }

        } else {

            PortOneV1Client.PaymentSnapshot pg = portOneClient.getPayment(req.paymentKey());

            boolean ourOrder = req.paymentKey().equals(pg.impUid())
                    && payment.getOrderId().equals(pg.merchantUid());

            // 우리 주문이 아니면 취소할 권한이 없으므로 PG 를 건드리지 않고 실패 처리만 한다.
            if (!ourOrder) {
                return fail(payment, "포트원 결제 정보가 주문과 일치하지 않습니다.");
            }

            // 우리 주문이지만 승인 상태가 아니면 취소할 결제가 없다.
            if (!"paid".equalsIgnoreCase(pg.status())) {
                return fail(payment, "결제가 승인되지 않았습니다.");
            }

            // 승인됐는데 금액이 다르면 실제 청구된 금액(pg.amount) 기준으로 취소한다.
            if (payment.getAmount().compareTo(pg.amount()) != 0
                    || payment.getAmount().compareTo(req.amount()) != 0) {
                return cancelAtPgAndFail(payment, req.paymentKey(), pg.amount(),
                        "결제 금액이 주문과 달라 결제를 취소했습니다.");
            }
        }

        if (bookingPort.isPaymentExpired(payment.getBookingId())) {
            return pointsOnly
                    ? fail(payment, "결제 마감 시간이 지났습니다.")
                    : cancelAtPgAndFail(payment, req.paymentKey(), payment.getAmount(),
                            "결제 마감 시간이 지나 결제를 취소했습니다.");
        }

        if (!bookingPort.markPaid(payment.getBookingId())) {
            String reason = "예매 상태 또는 사용 포인트 잔액이 변경되어 결제를 취소했습니다. 다시 시도해 주세요.";

            return pointsOnly
                    ? fail(payment, reason)
                    : cancelAtPgAndFail(payment, req.paymentKey(), payment.getAmount(), reason);
        }

        payment.markPaid(
                req.paymentKey(),
                payment.getPaymentMethod()
        );

        try {
            ticketService.issueTickets(
                    bookingPort.getBookingSeatIds(payment.getBookingId())
            );
        } catch (RuntimeException e) {
            // 예외로 트랜잭션이 롤백되면 DB 는 원래대로 돌아가지만 PG 결제는 남는다. PG 쪽만 보상 취소한다.
            log.error("티켓 발급 실패 - 결제 취소 시도. paymentId={}", paymentId, e);
            if (!pointsOnly) {
                cancelQuietly(req.paymentKey(), payment.getAmount(), "티켓 발급 실패로 결제를 취소했습니다.");
            }
            throw e;
        }

        return PaymentResponse.from(payment);
    }

    /** 검증 실패 처리: 결제 FAILED, 예약된 쿠폰 해제. PG 호출 없음. */
    private PaymentResponse fail(Payment payment, String reason) {
        payment.markFailed(reason);
        bookingPort.releaseReservedCoupon(payment.getBookingId());
        return PaymentResponse.from(payment);
    }

    /** PG 결제를 취소하고 실패 처리한다. 취소 호출이 실패해도 실패 기록은 남겨 관리자가 확인할 수 있게 한다. */
    private PaymentResponse cancelAtPgAndFail(Payment payment, String impUid, BigDecimal pgAmount, String reason) {
        String failReason = reason;

        if (!cancelQuietly(impUid, pgAmount, reason)) {
            failReason = reason + " (PG 자동 취소 실패 - 관리자 확인 필요)";
        }

        return fail(payment, failReason);
    }

    private boolean cancelQuietly(String impUid, BigDecimal amount, String reason) {
        try {
            portOneClient.cancelPayment(impUid, amount, reason);
            return true;
        } catch (RuntimeException e) {
            log.error("PG 결제 취소 실패. impUid={}, amount={}", impUid, amount, e);
            return false;
        }
    }

    @Transactional(readOnly = true)
    public PaymentResponse get(Long memberId, Long paymentId) {
        return PaymentResponse.from(findOwned(paymentId, memberId));
    }

    /**
     * 환불
     */
    @Transactional
    public void refund(
            Long bookingId,
            BigDecimal cancelFee,
            String reason
    ) {

        Payment payment = latest(bookingId);

        BigDecimal refundAmount = payment.getAmount()
                .subtract(cancelFee)
                .max(BigDecimal.ZERO);

        if (payment.getAmount().signum() > 0) {
            portOneClient.cancelPayment(
                    payment.getPaymentKey(),
                    refundAmount,
                    payment.getAmount(),
                    reason
            );
        }

        payment.markRefunded(refundAmount);

        bookingPort.restoreUsedPoints(bookingId);

        ticketService.cancelTickets(
                bookingPort.getBookingSeatIds(bookingId)
        );
    }

    /**
     * 결제 전 취소
     */
    @Transactional
    public void cancelBeforePay(Long bookingId) {
        // 만료된 예매에도 실패/취소된 결제 시도가 남을 수 있으므로 READY만 전이한다.
        paymentRepository.findFirstByBookingIdOrderByIdDesc(bookingId)
                .filter(payment -> payment.getStatus() == PaymentStatus.READY)
                .ifPresent(Payment::markCancelled);

        bookingPort.releaseReservedCoupon(bookingId);
    }

    private Payment find(Long id) {
        return paymentRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.PAYMENT_NOT_FOUND));
    }

    /**
     * 본인 예매의 결제만 조회·승인할 수 있다.
     */
    private Payment findOwned(Long paymentId, Long memberId) {

        Payment payment = find(paymentId);

        if (!bookingPort.isOwner(payment.getBookingId(), memberId)) {
            throw new BusinessException(ErrorCode.PAYMENT_NOT_FOUND);
        }

        return payment;
    }

    private Payment latest(Long bookingId) {
        return paymentRepository.findFirstByBookingIdOrderByIdDesc(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PAYMENT_NOT_FOUND));
    }
}
