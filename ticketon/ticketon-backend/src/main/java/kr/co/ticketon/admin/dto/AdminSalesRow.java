package kr.co.ticketon.admin.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.payment.entity.PaymentStatus;

/*
 * 매출 통계용 결제 한 건 (결제 + 예매 상태 + 공연).
 * AdminPaymentRepository.findSalesRowsBetween()의 JPQL "select new ..."로 만들어진다 → 파라미터 순서·타입 주의
 */
public record AdminSalesRow(
        Long bookingId,
        LocalDateTime paidAt,
        BigDecimal amount,
        BigDecimal refundAmount,
        PaymentStatus paymentStatus,
        String paymentMethod,
        BookingStatus bookingStatus,
        String performanceId,
        String performanceName,
        String genre
) {
    /* 결제 금액 */
    public long gross() {
        return amount.longValue();
    }

    /* 환불 금액 */
    public long refund() {
        return refundAmount == null ? 0 : refundAmount.longValue();
    }

    /* 순매출 = 결제 - 환불 */
    public long net() {
        return gross() - refund();
    }

    /* 환불 대기: 예매는 취소됐는데 결제는 아직 PAID */
    public boolean refundPending() {
        return paymentStatus == PaymentStatus.PAID && bookingStatus == BookingStatus.CANCELLED;
    }
}