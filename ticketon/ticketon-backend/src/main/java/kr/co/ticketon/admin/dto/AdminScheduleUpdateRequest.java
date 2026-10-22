package kr.co.ticketon.admin.dto;

import java.time.LocalDateTime;

import jakarta.validation.constraints.NotNull;

/*
 * 회차 시간 수정 요청.

 * 가격·좌석은 수정 X (바꾸려면 회차를 취소하고 새로 등록 해야합니다.)
 * 예매·선점된 좌석이 하나라도 있으면 수정할 수 없습니다.
 */
public record AdminScheduleUpdateRequest(

        @NotNull(message = "공연 시작 일시는 필수입니다.")
        LocalDateTime startAt,

        @NotNull(message = "공연 종료 일시는 필수입니다.")
        LocalDateTime endAt,

        @NotNull(message = "예매 오픈 일시는 필수입니다.")
        LocalDateTime bookingOpenAt,

        @NotNull(message = "예매 마감 일시는 필수입니다.")
        LocalDateTime bookingCloseAt
) {
}