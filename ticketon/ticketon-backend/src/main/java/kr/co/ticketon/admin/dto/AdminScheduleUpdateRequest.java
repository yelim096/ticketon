package kr.co.ticketon.admin.dto;

import java.time.LocalDateTime;
import java.util.Map;

import jakarta.validation.constraints.NotNull;

/*
 * 회차 수정 요청 (시간 + 좌석 등급별 가격).
 * 예매·선점된 좌석이 하나라도 있으면 수정할 수 없습니다. (이미 결제된 금액과 달라지지 않게)
 * seatPrices: 바꿀 등급만 { "VIP": 160000 } (선택). null·빈 값이면 가격은 그대로
 *   가격 범위(0 ~ 1천만 원)는 AdminScheduleSeatService.updatePrices 에서 검사
 * 예매 오픈·마감은 받지 않는다 (수정하면 예전에 넣은 값도 NULL 로 지워서 "공연 시작 전까지 예매"로 맞춘다)
 */
public record AdminScheduleUpdateRequest(

        @NotNull(message = "공연 시작 일시는 필수입니다.")
        LocalDateTime startAt,

        @NotNull(message = "공연 종료 일시는 필수입니다.")
        LocalDateTime endAt,

        Map<String, Long> seatPrices
) {
}