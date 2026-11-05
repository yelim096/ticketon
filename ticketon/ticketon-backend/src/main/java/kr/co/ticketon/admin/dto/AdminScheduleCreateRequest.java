package kr.co.ticketon.admin.dto;

import java.time.LocalDateTime;
import java.util.Map;

import jakarta.validation.constraints.NotNull;

/*
 * 회차 등록 요청.
 * seatPrices: 좌석 등급별 가격 { "VIP": 150000, "R": 120000 } (선택)
 *   비우거나 일부만 보내면 공연 가격 안내(pcseguidance)에서 읽은 가격을 쓴다 → 그래도 없는 등급이 있으면 등록 불가
 *   가격 범위(0 ~ 1천만 원)는 AdminScheduleSeatService.plan 에서 검사 (어느 등급이 틀렸는지 메시지에 담기 위해)
 * 예매 오픈·마감은 받지 않는다 → DB 에 NULL 로 저장
 *   예매 가능 시간 검사(BookingWindowValidator, 박지민 님)는 NULL 이면 오픈·마감을 건너뛰고
 *   "공연 시작 전까지"만 확인한다 → 등록 즉시 예매 오픈, 공연 당일 시작 직전까지 예매 가능 (KOPIS 회차와 같은 방식)
 */
public record AdminScheduleCreateRequest(

        @NotNull(message = "공연 시작 일시는 필수입니다.")
        LocalDateTime startAt,

        @NotNull(message = "공연 종료 일시는 필수입니다.")
        LocalDateTime endAt,

        Map<String, Long> seatPrices
) {
}