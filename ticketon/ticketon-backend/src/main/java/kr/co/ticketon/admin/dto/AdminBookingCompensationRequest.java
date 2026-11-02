package kr.co.ticketon.admin.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/*
 * 예매 건 보상 포인트 지급 요청 (좌석 파손·시설 문제 등).
 *   amount     : 지급 포인트. 관리자가 직접 입력 (관리자 포인트 지급과 같은 한도: 한 번에 1,000,000P 까지)
 *   reason     : 사유 → point_history.description 에 "[예매 보상] 예매번호 · 사유" 로 저장
 *   additional : 이 예매에 이미 보상한 이력이 있어도 추가로 지급할지 (화면에서 한 번 더 확인받고 true)
 */
public record AdminBookingCompensationRequest(
        @NotNull(message = "포인트를 입력해 주세요.")
        @Positive(message = "포인트는 1 이상이어야 합니다.")
        @Max(value = 1_000_000, message = "보상 포인트는 한 번에 1,000,000P 까지 지급할 수 있습니다.")
        Long amount,

        @NotBlank(message = "보상 사유를 입력해 주세요.")
        @Size(max = 200, message = "사유는 200자 이내로 입력해 주세요.")
        String reason,

        boolean additional
) {
}