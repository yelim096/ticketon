package kr.co.ticketon.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/*
 * 환불 대기(예매 CANCELLED + 결제 PAID) 정리 요청.
 * - pgRefund = true  : 포트원에 환불을 다시 요청 (PG 환불이 안 된 경우)
 * - pgRefund = false : PG 호출 없이 결제만 REFUNDED 로 (포트원 콘솔에서 이미 직접 환불한 경우)
 */
public record AdminRefundResolveRequest(
        @NotBlank(message = "처리 사유를 입력해 주세요.")
        @Size(max = 200, message = "처리 사유는 200자 이내로 입력해 주세요.")
        String reason,

        boolean pgRefund
) {
}