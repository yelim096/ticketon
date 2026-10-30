package kr.co.ticketon.seat.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import kr.co.ticketon.seat.dto.ScheduleInfoResponse;
import kr.co.ticketon.seat.service.ScheduleInfoService;

@RestController
@RequestMapping("/api/schedules/{scheduleId}/info")
public class ScheduleInfoController {

    private final ScheduleInfoService scheduleInfoService;

    public ScheduleInfoController(ScheduleInfoService scheduleInfoService) {
        this.scheduleInfoService = scheduleInfoService;
    }

    @GetMapping
    public ScheduleInfoResponse getInfo(@PathVariable Long scheduleId) {
        return scheduleInfoService.getInfo(scheduleId);
    }
}