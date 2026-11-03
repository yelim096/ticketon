
package kr.co.ticketon.admin.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record EventCouponRequest(

        @NotBlank(message = "쿠폰 이름은 필수입니다.")
        @Size(max = 100, message = "쿠폰 이름은 100자 이내여야 합니다.")
        String name,

        @Size(max = 500, message = "쿠폰 설명은 500자 이내여야 합니다.")
        String description,

        @NotBlank(message = "할인 유형은 필수입니다.")
        @Pattern(
                regexp = "FIXED|RATE",
                message = "할인 유형은 FIXED 또는 RATE만 가능합니다."
        )
        String discountType,

        @NotNull(message = "할인 금액 또는 할인율은 필수입니다.")
        @DecimalMin(
                value = "0.01",
                message = "할인 금액 또는 할인율은 0보다 커야 합니다."
        )
        BigDecimal discountValue,

        @DecimalMin(
                value = "0.00",
                message = "최소 주문 금액은 0 이상이어야 합니다."
        )
        BigDecimal minOrderAmount,

        @DecimalMin(
                value = "0.01",
                message = "최대 할인 금액은 0보다 커야 합니다."
        )
        BigDecimal maxDiscountAmount,

        @NotNull(message = "쿠폰 유효 시작 일시는 필수입니다.")
        LocalDateTime validFrom,

        @NotNull(message = "쿠폰 유효 종료 일시는 필수입니다.")
        LocalDateTime validUntil,

        @NotNull(message = "발급 수량은 필수입니다.")
        @Min(value = 1, message = "발급 수량은 1개 이상이어야 합니다.")
        Integer totalQuantity

) {}
