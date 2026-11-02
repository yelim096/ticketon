package kr.co.ticketon.admin.dto;

import java.time.LocalDateTime;

/*
 * 대시보드 "오늘·내일 공연 회차" 한 줄.
 *   totalSeats    : 회차 좌석 전체 (0 이면 좌석 없이 등록된 회차 → 예매 불가)
 *   bookedSeats   : 예매 완료(BOOKED)
 *   heldSeats     : 결제 중(HELD, 선점)
 *   blockedSeats  : 판매 중지(BLOCKED)
 *   availableSeats: 판매 가능(AVAILABLE)
 *   issuedTickets : 발급된 티켓 (취소 제외)
 *   enteredTickets: 그중 입장 완료(USED)
 */
public record AdminOperationScheduleRow(
        Long scheduleId,
        String performanceId,
        String performanceTitle,
        String venueName,
        LocalDateTime startAt,
        LocalDateTime endAt,
        long totalSeats,
        long bookedSeats,
        long heldSeats,
        long blockedSeats,
        long availableSeats,
        long issuedTickets,
        long enteredTickets
) {
}