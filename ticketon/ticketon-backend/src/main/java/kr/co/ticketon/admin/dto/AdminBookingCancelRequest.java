package kr.co.ticketon.admin.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/*
 * 관리자 예매 취소·환불 요청.
 * - reason   : 취소 사유 (PG 환불 요청에 같이 보냄)
 * - cancelFee: 취소 수수료. 비우면 0원 = 전액 환불
 */
public record AdminBookingCancelRequest(
        @NotBlank(message = "취소 사유를 입력해 주세요.")
        @Size(max = 200, message = "취소 사유는 200자 이내로 입력해 주세요.")
        String reason,

        @PositiveOrZero(message = "취소 수수료는 0원 이상이어야 합니다.")
        BigDecimal cancelFee
) {
    /* 수수료를 안 보내면 0원 */
    public BigDecimal cancelFeeOrZero() {
        return cancelFee == null ? BigDecimal.ZERO : cancelFee;
    }
}