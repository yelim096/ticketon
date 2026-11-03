package kr.co.ticketon.admin.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record CouponRequest(

        @Positive(message = "이벤트 ID는 양수여야 합니다.")
        Long eventId,

        @NotBlank(message = "쿠폰 이름은 필수입니다.")
        @Size(max = 100, message = "쿠폰 이름은 100자 이내여야 합니다.")
        String name,

        @Size(max = 500, message = "쿠폰 설명은 500자 이내여야 합니다.")
        String description,

        @NotBlank(message = "할인 방식은 필수입니다.")
        String discountType,

        @NotNull(message = "할인 값은 필수입니다.")
        @DecimalMin(value = "0.01", message = "할인 값은 0보다 커야 합니다.")
        @Digits(integer = 12, fraction = 0, message = "할인 값은 정수로 입력해야 합니다.")
        BigDecimal discountValue,

        @DecimalMin(value = "0", message = "최소 주문 금액은 0 이상이어야 합니다.")
        @Digits(integer = 12, fraction = 0, message = "최소 주문 금액은 정수로 입력해야 합니다.")
        BigDecimal minOrderAmount,

        @DecimalMin(value = "0.01", message = "최대 할인 금액은 0보다 커야 합니다.")
        @Digits(integer = 12, fraction = 0, message = "최대 할인 금액은 정수로 입력해야 합니다.")
        BigDecimal maxDiscountAmount,

        @NotNull(message = "쿠폰 시작 일시는 필수입니다.")
        LocalDateTime validFrom,

        @NotNull(message = "쿠폰 종료 일시는 필수입니다.")
        LocalDateTime validUntil,

        @Positive(message = "발급 수량은 양수여야 합니다.")
        Integer totalQuantity
) {
}