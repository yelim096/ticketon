package kr.co.ticketon.admin.dto;

import java.time.LocalDateTime;
import java.util.List;

/*
 * 회차 좌석 현황 (회차 정보 + 좌석 전체).
 *   placeName : 좌석을 만든 세부 공연장(홀) 이름 (좌석 없는 회차면 null)
 *   editable  : 취소되지 않은 회차만 true → 판매 중지·재개 버튼 표시
 * 상태별·등급별 집계는 화면에서 seats 로 계산한다 (좌석 수천 개 수준이라 충분)
 */
public record AdminSeatStatusResponse(
        Long scheduleId,
        String performanceId,
        String performanceTitle,
        String venueName,
        String placeName,
        LocalDateTime startAt,
        String scheduleStatus,
        boolean editable,
        List<AdminSeatStatusRow> seats
) {
}