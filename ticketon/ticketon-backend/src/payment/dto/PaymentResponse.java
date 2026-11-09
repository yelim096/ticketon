package kr.co.ticketon.payment.dto;

import kr.co.ticketon.payment.entity.Payment;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PaymentResponse(
        Long paymentId, Long bookingId, String paymentKey, String orderId, String paymentMethod,
        BigDecimal amount, String status, String failReason, BigDecimal refundAmount,
        LocalDateTime paidAt, LocalDateTime refundedAt) {

    public static PaymentResponse from(Payment p) {
        return new PaymentResponse(p.getId(), p.getBookingId(), p.getPaymentKey(), p.getOrderId(),
                p.getPaymentMethod(), p.getAmount(), p.getStatus().name(), p.getFailReason(),
                p.getRefundAmount(), p.getPaidAt(), p.getRefundedAt());
    }
}
