package kr.co.ticketon.payment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

/**
 * 결제 준비 요청.
 * pointAmount: 사용할 포인트를 직접 입력한 값 (0 이상). 보내면 이 값을 쓰고 usePoints 는 무시한다.
 *              보내지 않으면(null) 예전처럼 usePoints=true → 쓸 수 있는 만큼 전액, false → 사용 안 함.
 */
public record PaymentCreateRequest(
        @NotNull Long bookingId,
        @NotBlank String paymentMethod,
        boolean usePoints,
        Long memberCouponId,
        @PositiveOrZero Long pointAmount) {

    /** 서버에 넘길 사용 포인트 요청값: null = 쓸 수 있는 만큼 전액 */
    public Long requestedPoints() {
        if (pointAmount != null) {
            return pointAmount;
        }
        return usePoints ? null : 0L;
    }
}
