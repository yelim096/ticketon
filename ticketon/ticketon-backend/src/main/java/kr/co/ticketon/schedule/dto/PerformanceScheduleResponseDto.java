package kr.co.ticketon.schedule.dto;

import kr.co.ticketon.schedule.entity.PerformanceSchedule;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
public class PerformanceScheduleResponseDto {

    private Long scheduleId;
    private LocalDateTime startAt;
    private LocalDateTime endAt;
    private LocalDateTime bookingOpenAt;
    private LocalDateTime bookingCloseAt;
    private String status;

    public PerformanceScheduleResponseDto(PerformanceSchedule schedule) {
        this.scheduleId = schedule.getScheduleId();
        this.startAt = schedule.getStartAt();
        this.endAt = schedule.getEndAt();
        this.bookingOpenAt = schedule.getBookingOpenAt();
        this.bookingCloseAt = schedule.getBookingCloseAt();
        this.status = schedule.getStatus();
    }
}