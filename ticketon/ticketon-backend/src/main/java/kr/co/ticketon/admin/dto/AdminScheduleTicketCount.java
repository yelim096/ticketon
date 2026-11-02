package kr.co.ticketon.admin.dto;

// 회차별 티켓 수 (취소 제외) + 그중 입장 완료 수 (대시보드 집계용)
public record AdminScheduleTicketCount(
        Long scheduleId,
        Long issuedCount,
        Long enteredCount
) {
}