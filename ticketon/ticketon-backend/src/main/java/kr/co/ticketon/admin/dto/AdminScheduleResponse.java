package kr.co.ticketon.admin.dto;

import java.time.LocalDateTime;

import kr.co.ticketon.schedule.entity.PerformanceSchedule;

/*
 * 관리자 회차 목록/상세 응답.
 * totalSeats: 이 회차에 생성된 좌석 수
 * availableSeats: 지금 선점·예매 가능한 좌석 수
 */
public record AdminScheduleResponse(
        Long scheduleId,
        String performanceId,
        String venueId,
        LocalDateTime startAt,
        LocalDateTime endAt,
        LocalDateTime bookingOpenAt,
        LocalDateTime bookingCloseAt,
        String status,
        long totalSeats,
        long availableSeats
) {

    /* seatCount가 null이면 좌석이 없는 회차 (좌석 연동 전에 등록된 회차 등) → 0 */
    public static AdminScheduleResponse from(PerformanceSchedule schedule, AdminScheduleSeatCount seatCount) {
        return new AdminScheduleResponse(
                schedule.getScheduleId(),
                // LAZY 연관이지만 ID만 꺼내므로 추가 쿼리가 나가지 않는다
                schedule.getPerformance().getPerformanceId(),
                schedule.getVenue().getVenueId(),
                schedule.getStartAt(),
                schedule.getEndAt(),
                schedule.getBookingOpenAt(),
                schedule.getBookingCloseAt(),
                schedule.getStatus(),
                seatCount != null ? seatCount.totalSeats() : 0L,
                seatCount != null ? seatCount.availableSeats() : 0L
        );
    }
}