package kr.co.ticketon.seat.controller;

import kr.co.ticketon.seat.dto.SeatResponseDto;
import kr.co.ticketon.seat.entity.ScheduleSeatStatus;
import kr.co.ticketon.seat.service.SeatService;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/schedules/{scheduleId}/seats")
public class SeatController {

    private final SeatService seatService;

    public SeatController(SeatService seatService) {
        this.seatService = seatService;
    }

    /**
     * 특정 공연 회차의 전체 좌석 조회
     */
    @GetMapping
    public List<SeatResponseDto> getSeatsBySchedule(
            @PathVariable Long scheduleId
    ) {
        return seatService.getSeatsBySchedule(scheduleId);
    }

    /**
     * 특정 공연 회차의 좌석을 상태별로 조회
     */
    @GetMapping("/status")
    public List<SeatResponseDto> getSeatsByScheduleAndStatus(
            @PathVariable Long scheduleId,
            @RequestParam ScheduleSeatStatus status
    ) {
        return seatService.getSeatsByScheduleAndStatus(scheduleId, status);
    }
}
