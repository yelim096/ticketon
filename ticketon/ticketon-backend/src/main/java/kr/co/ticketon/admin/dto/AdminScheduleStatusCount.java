package kr.co.ticketon.admin.dto;

import kr.co.ticketon.seat.entity.ScheduleSeatStatus;

// 회차별·상태별 좌석 수 (대시보드 집계용, JPQL group by 결과)
public record AdminScheduleStatusCount(
        Long scheduleId,
        ScheduleSeatStatus status,
        Long seatCount
) {
}