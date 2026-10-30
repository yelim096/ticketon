package kr.co.ticketon.admin.dto;

import java.time.LocalDateTime;

/*
 * 오늘 회차별 입장 현황 한 줄.
 * issuedCount = 취소되지 않은 티켓 수 (ISSUED + USED), enteredCount = 그중 입장 완료(USED)
 * JPQL "select new ..."로 만들어진다 → 파라미터 순서·타입 주의
 */
public record AdminTodayEntryResponse(
        Long scheduleId,
        String performanceTitle,
        String venueName,
        LocalDateTime startAt,
        Long enteredCount,
        Long issuedCount
) {
}