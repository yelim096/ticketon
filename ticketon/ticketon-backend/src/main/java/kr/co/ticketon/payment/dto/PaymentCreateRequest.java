
package kr.co.ticketon.payment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record PaymentCreateRequest(
        @NotNull Long bookingId,
        @NotBlank String paymentMethod,
        boolean usePoints,
        Long memberCouponId
) {}
