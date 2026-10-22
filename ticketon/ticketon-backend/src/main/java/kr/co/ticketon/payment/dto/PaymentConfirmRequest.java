package kr.co.ticketon.payment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record PaymentConfirmRequest(@NotBlank String paymentKey, @NotNull BigDecimal amount) {}
