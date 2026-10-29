package kr.co.ticketon.admin.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/*
 * 관리자 포인트 지급·회수 요청 (둘 다 같은 형식, 지급/회수는 주소로 구분).
 * amount 는 항상 양수로 받고, 회수일 때 서비스에서 - 를 붙인다.
 */
public record AdminPointRequest(
        @NotNull(message = "포인트를 입력해 주세요.")
        @Positive(message = "포인트는 1 이상이어야 합니다.")
        @Max(value = 1_000_000, message = "한 번에 1,000,000P 까지 처리할 수 있습니다.")
        Long amount,

        @NotBlank(message = "사유를 입력해 주세요.")
        @Size(max = 300, message = "사유는 300자 이내로 입력해 주세요.")
        String reason
) {
}