package kr.co.ticketon.admin.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

// TODO(좌석 연동): 좌석 생성을 붙일 때 등급별 가격(Map<String, BigDecimal> gradePrices) 추가
public record AdminScheduleCreateRequest(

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