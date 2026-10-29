package kr.co.ticketon.admin.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import kr.co.ticketon.booking.entity.Booking;
import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.payment.entity.Payment;
import kr.co.ticketon.payment.entity.PaymentStatus;
import kr.co.ticketon.schedule.entity.PerformanceSchedule;

/*
 * 예매 CSV 한 줄. 목록 화면(AdminBookingListResponse)보다 정산에 필요한 값이 더 들어간다
 * (이메일, 공연장, 결제수단·결제일시, 환불액, 취소 정보)
 */
public record AdminBookingExportRow(
        String bookingNumber,
        LocalDateTime createdAt,
        BookingStatus status,
        String loginId,
        String nickname,
        String email,
        String performanceTitle,
        LocalDateTime startAt,
        String venueName,
        long seatCount,
        BigDecimal totalAmount,
        BigDecimal discountAmount,
        BigDecimal finalAmount,
        PaymentStatus paymentStatus,
        String paymentMethod,
        LocalDateTime paidAt,
        BigDecimal refundAmount,
        LocalDateTime cancelledAt,
        String cancelledBy,
        BigDecimal cancelFee
) {
    public static AdminBookingExportRow of(Booking b, PerformanceSchedule schedule, long seatCount, Payment payment) {
        return new AdminBookingExportRow(
                b.getBookingNumber(),
                b.getCreatedAt(),
                b.getStatus(),
                b.getMember().getLoginId(),
                b.getMember().getNickname(),
                b.getMember().getEmail(),
                schedule != null ? schedule.getPerformance().getPrfnm() : null,
                schedule != null ? schedule.getStartAt() : null,
                schedule != null ? schedule.getVenue().getFcltynm() : null,
                seatCount,
                b.getTotalAmount(),
                AdminBookingListResponse.discountOf(b),
                b.getFinalAmount(),
                payment != null ? payment.getStatus() : null,
                payment != null ? payment.getPaymentMethod() : null,
                payment != null ? payment.getPaidAt() : null,
                payment != null ? payment.getRefundAmount() : null,
                b.getCancelledAt(),
                b.getCancelledBy(),
                b.getCancelFee()
        );
    }
}