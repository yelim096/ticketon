package kr.co.ticketon.payment.dto;

import java.math.BigDecimal;

public record PaymentSummarySeat(
        String label,
        BigDecimal amount,
        boolean wheelchair,
        String ticketType
) {}
