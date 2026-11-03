package kr.co.ticketon.admin.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import kr.co.ticketon.booking.entity.Booking;
import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.payment.entity.Payment;
import kr.co.ticketon.payment.entity.PaymentStatus;
import kr.co.ticketon.schedule.entity.PerformanceSchedule;
import kr.co.ticketon.ticket.entity.TicketStatus;

// 관리자 예매 상세 (회원·공연·좌석·티켓·결제를 한 번에)
public record AdminBookingDetailResponse(
        Long bookingId,
        String bookingNumber,
        BookingStatus status,
        LocalDateTime createdAt,
        LocalDateTime paymentDueAt,
        String cancelledBy,          // MEMBER / ADMIN / SYSTEM
        BigDecimal cancelFee,
        LocalDateTime cancelledAt,
        BigDecimal totalAmount,
        BigDecimal discountAmount,
        BigDecimal couponDiscount,       // 쿠폰 할인
        BigDecimal pointUsed,            // 결제에 쓴 포인트 → 환불하면 전액 회원에게 복구됨 (PaymentService.refund → restoreUsedPoints)
        BigDecimal finalAmount,
        MemberInfo member,
        String performanceId,
        Long scheduleId,             // 좌석 배치도 링크용 (/admin/schedules/{scheduleId}/seats)
        String performanceTitle,
        LocalDateTime startAt,
        String venueName,
        List<SeatItem> seats,
        PaymentInfo payment          // 결제가 없으면 null
) {
    public record MemberInfo(Long memberId, String loginId, String nickname, String email) {
    }

    public record SeatItem(
            Long bookingSeatId,
            Long scheduleSeatId,          // 배치도에서 이 좌석을 강조할 때 사용
            String seatGrade,
            String section,
            String rowLabel,
            String seatNumber,
            BigDecimal price,
            String ticketNumber,          // 티켓이 없으면 null
            TicketStatus ticketStatus
    ) {
    }

    public record PaymentInfo(
            Long paymentId,
            String method,
            String paymentKey,
            BigDecimal amount,
            PaymentStatus status,
            LocalDateTime paidAt,
            BigDecimal refundAmount,
            LocalDateTime refundedAt
    ) {
        public static PaymentInfo from(Payment p) {
            return new PaymentInfo(p.getId(), p.getPaymentMethod(), p.getPaymentKey(), p.getAmount(),
                    p.getStatus(), p.getPaidAt(), p.getRefundAmount(), p.getRefundedAt());
        }
    }

    public static AdminBookingDetailResponse of(Booking b, PerformanceSchedule schedule,
                                                List<SeatItem> seats, Payment payment) {
        return new AdminBookingDetailResponse(
                b.getBookingId(),
                b.getBookingNumber(),
                b.getStatus(),
                b.getCreatedAt(),
                b.getPaymentDueAt(),
                b.getCancelledBy(),
                b.getCancelFee(),
                b.getCancelledAt(),
                b.getTotalAmount(),
                AdminBookingListResponse.discountOf(b),
                zeroIfNull(b.getCouponDiscount()),
                zeroIfNull(b.getPointUsed()),
                b.getFinalAmount(),
                new MemberInfo(b.getMember().getId(), b.getMember().getLoginId(),
                        b.getMember().getNickname(), b.getMember().getEmail()),
                schedule != null ? schedule.getPerformance().getPerformanceId() : null,
                b.getScheduleId(),
                schedule != null ? schedule.getPerformance().getPrfnm() : null,
                schedule != null ? schedule.getStartAt() : null,
                schedule != null ? schedule.getVenue().getFcltynm() : null,
                seats,
                payment != null ? PaymentInfo.from(payment) : null
        );
    }

    private static BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}