package kr.co.ticketon.seat.dto;

import java.time.LocalDateTime;
import java.util.List;

public record ScheduleInfoResponse(
        Long scheduleId,
        String performanceId,
        String performanceTitle,
        String venueName,
        LocalDateTime startAt,
        List<ScheduleOption> schedules
) {
    /** 같은 공연의 선택 가능한 회차 */
    public record ScheduleOption(Long scheduleId, LocalDateTime startAt) {}
}