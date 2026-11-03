package kr.co.ticketon.admin.dto;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/*
 * 좌석 판매 중지·재개 요청 (같은 형식).
 * 한 번에 너무 많이 보내면 IN 절이 커지므로 1000석까지 (그보다 많으면 화면에서 나눠 보냄)
 */
public record AdminSeatBlockRequest(
        @NotEmpty(message = "좌석을 하나 이상 선택해 주세요.")
        @Size(max = 1000, message = "한 번에 1000석까지 처리할 수 있습니다.")
        List<@NotNull Long> scheduleSeatIds
) {
}