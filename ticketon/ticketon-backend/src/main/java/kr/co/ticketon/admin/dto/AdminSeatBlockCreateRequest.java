package kr.co.ticketon.admin.dto;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/*
 * 좌석 판매 중지 요청 (사유 필수).
 * 판매 재개는 사유가 필요 없어서 기존 AdminSeatBlockRequest 를 그대로 쓴다
 */
public record AdminSeatBlockCreateRequest(
        @NotEmpty(message = "좌석을 하나 이상 선택해 주세요.")
        @Size(max = 1000, message = "한 번에 1000석까지 처리할 수 있습니다.")
        List<@NotNull Long> scheduleSeatIds,

        @NotBlank(message = "판매 중지 사유를 입력해 주세요.")
        @Size(max = 200, message = "판매 중지 사유는 200자까지 입력할 수 있습니다.")
        String reason
) {
}