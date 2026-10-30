package kr.co.ticketon.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/*
 * 예매가 있는 회차 취소 요청.
 * reason: 취소 사유 — 예매마다 PG 환불 사유로 "[회차 취소] 사유" 형태로 남는다
 *         (관리자 예매 취소 사유가 200자까지라서, 앞머리 8자를 빼고 180자로 제한)
 */
public record AdminScheduleCancelRequest(
        @NotBlank(message = "취소 사유를 입력해 주세요.")
        @Size(max = 180, message = "취소 사유는 180자 이내로 입력해 주세요.")
        String reason
) {
}