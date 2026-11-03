package kr.co.ticketon.payment.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** 결제 화면(PaymentPage)에 보여줄 예매 요약. 금액은 모두 서버(booking) 값이다. */
public record PaymentSummaryResponse(
        Long bookingId,
        String bookingNumber,
        String performanceTitle,
        String startAt,
        String venueName,
        List<String> seats,
        BigDecimal totalAmount,
        BigDecimal discountAmount,
        BigDecimal bookingFee,
        BigDecimal finalAmount,
        LocalDateTime paymentDueAt,
        long availablePoints,
        long appliedPoints,
        List<Object> availableCoupons,
        String buyerName,
        String buyerEmail,
        String poster,
        Long scheduleId,
        List<PaymentSummarySeat> seatDetails,
        String buyerPhone) {}

        String posterUrl
) {}

