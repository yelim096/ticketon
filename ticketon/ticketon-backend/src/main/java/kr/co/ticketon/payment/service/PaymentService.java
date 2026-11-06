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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PaymentService {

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

        if (payment.getStatus() == PaymentStatus.PAID) {
            if (req.paymentKey().equals(payment.getPaymentKey())) {
                return PaymentResponse.from(payment);
            }

            throw new BusinessException(ErrorCode.PAYMENT_ALREADY_PAID);
        }

        if (payment.getAmount().compareTo(req.amount()) != 0) {
            payment.markFailed("결제 정보 불일치");
            bookingPort.releaseReservedCoupon(payment.getBookingId());
            return PaymentResponse.from(payment);
        }

        boolean pointsOnly = payment.getAmount().signum() == 0;

        if (pointsOnly) {

            if (req.amount().signum() != 0
                    || !("POINTS-" + paymentId).equals(req.paymentKey())) {

                payment.markFailed("포인트 전액 결제 정보가 일치하지 않습니다.");
                bookingPort.releaseReservedCoupon(payment.getBookingId());

                return PaymentResponse.from(payment);
            }

        } else {

            PortOneV1Client.PaymentSnapshot pgPayment =
                    portOneClient.getPayment(req.paymentKey());

            if (!req.paymentKey().equals(pgPayment.impUid())
                    || !payment.getOrderId().equals(pgPayment.merchantUid())
                    || payment.getAmount().compareTo(pgPayment.amount()) != 0
                    || !"paid".equalsIgnoreCase(pgPayment.status())) {

                payment.markFailed("포트원 결제 정보가 주문과 일치하지 않습니다.");
                bookingPort.releaseReservedCoupon(payment.getBookingId());

                return PaymentResponse.from(payment);
            }
        }

        if (!bookingPort.markPaid(payment.getBookingId())) {

            if (!pointsOnly) {
                portOneClient.cancelPayment(
                        req.paymentKey(),
                        payment.getAmount(),
                        "포인트 잔액 확인 실패"
                );
            }

            payment.markFailed(
                    "사용 포인트 잔액이 변경되어 결제를 취소했습니다. 다시 시도해 주세요."
            );

            bookingPort.releaseReservedCoupon(payment.getBookingId());

            return PaymentResponse.from(payment);
        }

        payment.markPaid(
                req.paymentKey(),
                payment.getPaymentMethod()
        );

        ticketService.issueTickets(
                bookingPort.getBookingSeatIds(payment.getBookingId())
        );

        return PaymentResponse.from(payment);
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
