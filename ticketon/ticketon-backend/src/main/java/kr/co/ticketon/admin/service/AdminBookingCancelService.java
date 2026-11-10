package kr.co.ticketon.admin.service;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.co.ticketon.admin.dto.AdminBookingCancelRequest;
import kr.co.ticketon.admin.repository.AdminBookingRepository;
import kr.co.ticketon.admin.repository.AdminBookingSeatRepository;
import kr.co.ticketon.admin.repository.AdminPaymentRepository;
import kr.co.ticketon.booking.entity.Booking;
import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.payment.entity.Payment;
import kr.co.ticketon.payment.entity.PaymentStatus;
import kr.co.ticketon.payment.service.PaymentService;
import kr.co.ticketon.seat.entity.ScheduleSeat;
import kr.co.ticketon.seat.entity.ScheduleSeatStatus;
import kr.co.ticketon.seat.repository.ScheduleSeatRepository;
import kr.co.ticketon.ticket.entity.TicketStatus;
import kr.co.ticketon.ticket.repository.TicketRepository;
import kr.co.ticketon.admin.dto.AdminRefundResolveRequest;
import kr.co.ticketon.ticket.entity.Ticket;
import lombok.extern.slf4j.Slf4j;
import lombok.RequiredArgsConstructor;

/*
 * 관리자 예매 취소·환불.
 *
 * 회원 취소(BookingCancelService.cancelMyBooking)는 "본인 예매인지" 검사가 들어 있어서
 * 관리자는 그대로 쓸 수 없다 → 같은 순서로 관리자용을 따로 만든다.
 * 환불(PG 취소 + 결제 REFUNDED + 포인트 복구 + 티켓 취소)은 연승혁 님 PaymentService.refund 를 그대로 호출한다.
 *
 * 공연 당일·공연 후 취소 금지(BookingCancellationPolicy)는 회원 취소에만 적용한다.
 * 관리자 취소는 날짜 제한 없음 → 공연 당일 갑작스러운 공연 취소(회차 일괄 환불)도 처리할 수 있어야 하기 때문.
 * 대신 이미 입장한(USED) 티켓이 있으면 아래 5번에서 막으므로, 공연을 본 관객에게 환불되는 일은 없다.
 *
 * 순서가 중요한 이유:
 *   PG 환불은 외부 결제사에 실제로 돈을 돌려주는 요청이라 DB처럼 롤백이 안 된다.
 *   그래서 "실패할 수 있는 검사"를 전부 먼저 끝내고, PG 환불은 마지막 쪽에서 한 번만 호출한다.
 */

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminBookingCancelService {

    private static final String CANCELLED_BY_ADMIN = "ADMIN";

    private final AdminBookingRepository bookingRepository;
    private final AdminBookingSeatRepository bookingSeatRepository;
    private final AdminPaymentRepository paymentRepository;
    private final ScheduleSeatRepository scheduleSeatRepository;   // 박지민 님 Repository (잠금 조회만 사용)
    private final TicketRepository ticketRepository;               // 연승혁 님 Repository (조회만)
    private final PaymentService paymentService;                   // 연승혁 님 환불 로직
    private final AdminNotificationPublisher notificationPublisher; // 회원 알림 (커밋 뒤 저장)

    /* 관리자 개별 취소 (예매 관리 화면) */
    @Transactional
    public void cancel(Long bookingId, AdminBookingCancelRequest request) {
        cancel(bookingId, request, null);
    }


    /*
     * 환불 대기 정리: 예매는 취소(CANCELLED)됐는데 결제가 아직 결제 완료(PAID)인 건.
     * 정상 흐름(회원·관리자 취소)에서는 환불과 취소가 한 트랜잭션이라 생기지 않고,
     * DB 직접 수정·버그 등으로 어긋났을 때 관리자가 손으로 맞추는 용도.
     *
     * 환불 금액 = 결제 금액 - 취소 때 기록된 수수료(booking.cancelFee)
     * 좌석은 취소 때 이미 반납됐으므로 건드리지 않는다.
     * 사용 포인트 복구는 연승혁 님 SQL 이 "예매 CONFIRMED"일 때만 동작해서 여기서는 되지 않는다
     *   → 필요하면 회원 상세의 [포인트 지급]으로 따로 돌려준다
     */
    @Transactional
    public void resolveRefundPending(Long bookingId, AdminRefundResolveRequest request) {

        // 1) 예매를 잠그고 조회 → 두 관리자가 동시에 눌러도 한 번만 처리
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));

        // 2) 환불 대기인지 확인: 예매 취소 + 최근 결제 PAID
        Payment payment = paymentRepository.findFirstByBookingIdOrderByIdDesc(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PAYMENT_NOT_FOUND));
        if (booking.getStatus() != BookingStatus.CANCELLED || payment.getStatus() != PaymentStatus.PAID) {
            throw new BusinessException(ErrorCode.INVALID_PAYMENT_STATUS);
        }

        // 3) 환불 금액 확인 (실제 결제가 있었는데 0원 환불이면 포트원이 전액 취소로 볼 수 있어서 막음)
        BigDecimal cancelFee = booking.getCancelFee() == null ? BigDecimal.ZERO : booking.getCancelFee();
        BigDecimal refundAmount = payment.getAmount().subtract(cancelFee).max(BigDecimal.ZERO);
        if (payment.getAmount().signum() > 0 && refundAmount.signum() == 0) {
            throw new BusinessException(ErrorCode.REFUND_AMOUNT_INVALID);
        }

        String reason = request.reason().trim();
        if (request.pgRefund()) {
            // 4-1) 포트원에 환불 다시 요청 → 결제 REFUNDED → 티켓 CANCELLED (연승혁 님 로직 그대로)
            //      PG 가 실패하면 예외 → 전부 롤백 → 환불 대기 그대로 남음
            paymentService.refund(bookingId, cancelFee, "[환불 재처리] " + reason);
        } else {
            // 4-2) 이미 포트원 콘솔에서 환불한 경우: PG 호출 없이 상태만 맞춘다
            payment.markRefunded(refundAmount);
            List<Long> bookingSeatIds = bookingSeatRepository.findBookingSeatIdsByBookingId(bookingId);
            if (!bookingSeatIds.isEmpty()) {
                ticketRepository.findByBookingSeatIdInForUpdate(bookingSeatIds).forEach(Ticket::cancel);
            }
        }

        log.info("[AUDIT] 환불 대기 정리: bookingId={} pgRefund={} refundAmount={} reason={}",
                bookingId, request.pgRefund(), refundAmount, reason);
    }

    /*
     * @param scheduleReason 회차 취소(AdminScheduleCancelService)에서 부르면 회원에게 보여 줄 사유, 개별 취소면 null
     *                       → 알림 종류(회차 취소 / 예매 취소)와 문구만 달라지고 취소 처리는 같다
     */
    @Transactional
    public void cancel(Long bookingId, AdminBookingCancelRequest request, String scheduleReason) {

        // 1) 예매를 잠그고 조회 → 회원이 같은 순간 취소해도 한쪽만 처리된다
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));

        // 2) 예매 확정(CONFIRMED)만 관리자 취소 가능
        //    PENDING 은 결제 기한이 지나면 자동 만료되므로 관리자가 건드리지 않는다
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_CANCELLABLE);
        }

        // 3) 가장 최근 결제가 결제 완료(PAID)여야 환불할 수 있다
        Payment payment = paymentRepository.findFirstByBookingIdOrderByIdDesc(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PAYMENT_NOT_FOUND));
        if (payment.getStatus() != PaymentStatus.PAID) {
            throw new BusinessException(ErrorCode.INVALID_PAYMENT_STATUS);
        }

        // 4) 수수료 확인 (환불액 = 결제금액 - 수수료)
        //    - 결제금액보다 클 수 없다
        //    - 실제 결제가 있었는데 환불액이 0원이 되면 안 된다: 포트원 V1 은 취소 금액 0을 "전액 취소"로 볼 수 있음
        BigDecimal cancelFee = request.cancelFeeOrZero();
        BigDecimal paidAmount = payment.getAmount();
        boolean feeTooLarge = paidAmount.signum() > 0
                ? cancelFee.compareTo(paidAmount) >= 0
                : cancelFee.signum() > 0;   // 포인트 전액 결제(0원)는 수수료도 0원만
        if (feeTooLarge) {
            throw new BusinessException(ErrorCode.REFUND_AMOUNT_INVALID);
        }

        // 5) 이미 입장한(USED) 티켓이 있으면 취소 불가
        //    refund() 안의 티켓 취소에서도 막히지만, 그때는 PG 환불이 이미 나간 뒤라서 여기서 먼저 확인한다
        List<Long> bookingSeatIds = bookingSeatRepository.findBookingSeatIdsByBookingId(bookingId);
        boolean hasUsedTicket = !bookingSeatIds.isEmpty()
                && ticketRepository.findByBookingSeatIdInForUpdate(bookingSeatIds).stream()
                .anyMatch(ticket -> ticket.getStatus() == TicketStatus.USED);
        if (hasUsedTicket) {
            throw new BusinessException(ErrorCode.TICKET_ALREADY_USED);
        }

        // 6) 좌석을 잠그고 다시 판매 가능(AVAILABLE)으로 되돌린다
        List<Long> scheduleSeatIds = bookingSeatRepository.findScheduleSeatIdsByBookingId(bookingId);
        if (!scheduleSeatIds.isEmpty()) {
            List<ScheduleSeat> seats = scheduleSeatRepository.findAllByIdsWithLock(scheduleSeatIds);

            // 좌석이 빠졌거나 BOOKED 가 아니면 데이터가 어긋난 것 → 환불 전에 멈춘다
            boolean seatMismatch = seats.size() != scheduleSeatIds.size()
                    || seats.stream().anyMatch(seat -> seat.getStatus() != ScheduleSeatStatus.BOOKED);
            if (seatMismatch) {
                throw new BusinessException(ErrorCode.DATA_CONFLICT);
            }
            seats.forEach(ScheduleSeat::releaseBookedSeat);
        }

        // 7) 환불: PG 취소 → 결제 REFUNDED → 사용 포인트 복구 → 티켓 CANCELLED
        //    포인트 복구 SQL 이 "booking.status = 'CONFIRMED'" 일 때만 동작하므로
        //    회원 취소와 똑같이 예매 상태를 바꾸기(8번) 전에 호출해야 한다
        paymentService.refund(bookingId, cancelFee, "[관리자 취소] " + request.reason().trim());

        // 8) 예매 취소 (취소 주체 ADMIN, 수수료 기록)
        booking.cancel(CANCELLED_BY_ADMIN, cancelFee);

        // 9) 회원 알림 (이 트랜잭션이 커밋된 뒤에 저장됨 → 위에서 실패하면 알림도 안 감)
        notificationPublisher.bookingCancelled(booking, paidAmount.subtract(cancelFee), scheduleReason);
    }
}