package kr.co.ticketon.admin.dto;

import java.time.LocalDateTime;

import kr.co.ticketon.schedule.entity.PerformanceSchedule;

/*
 * 관리자 회차 목록/상세 응답.
 * totalSeats: 이 회차에 생성된 좌석 수
 * availableSeats: 아직 예매·선점되지 않은 좌석 수
 */
//TODO(좌석 연동): totalSeats(전체 좌석 수), availableSeats(남은 좌석 수) 추가
public record AdminScheduleResponse(
        Long scheduleId,
        String performanceId,
        String venueId,
        LocalDateTime startAt,
        LocalDateTime endAt,
        LocalDateTime bookingOpenAt,
        LocalDateTime bookingCloseAt,
        String status
) {

    public static AdminScheduleResponse from(PerformanceSchedule schedule) {
        return new AdminScheduleResponse(
                schedule.getScheduleId(),
                // LAZY 연관이지만 ID만 꺼내므로 추가 쿼리가 나가지 않는다
                schedule.getPerformance().getPerformanceId(),
                schedule.getVenue().getVenueId(),
                schedule.getStartAt(),
                schedule.getEndAt(),
                schedule.getBookingOpenAt(),
                schedule.getBookingCloseAt(),
                schedule.getStatus()
        );
    }
}