package kr.co.ticketon.admin.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import kr.co.ticketon.admin.dto.AdminScheduleCreateRequest;
import kr.co.ticketon.admin.dto.AdminScheduleResponse;
import kr.co.ticketon.admin.dto.AdminScheduleUpdateRequest;
import kr.co.ticketon.admin.service.AdminScheduleService;
import kr.co.ticketon.global.response.ApiResponse;
import lombok.RequiredArgsConstructor;

/*
 * 관리자 회차 관리 API.
 * URL이 /performances/... 로 시작해도 회차 데이터를 다루므로 이 Controller에 둔다.
 */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminScheduleController {

    private final AdminScheduleService adminScheduleService;

    /* 공연의 회차 목록 */
    @GetMapping("/performances/{performanceId}/schedules")
    public ApiResponse<List<AdminScheduleResponse>> getSchedules(@PathVariable String performanceId) {
        return ApiResponse.ok(adminScheduleService.getSchedules(performanceId));
    }

    /* 회차 등록 */
    @PostMapping("/performances/{performanceId}/schedules")
    public ApiResponse<AdminScheduleResponse> createSchedule(
            @PathVariable String performanceId,
            @Valid @RequestBody AdminScheduleCreateRequest request) {
        return ApiResponse.ok(adminScheduleService.createSchedule(performanceId, request));
    }

    /* 회차 시간 수정 */
    @PutMapping("/schedules/{scheduleId}")
    public ApiResponse<AdminScheduleResponse> updateSchedule(
            @PathVariable Long scheduleId,
            @Valid @RequestBody AdminScheduleUpdateRequest request) {
        return ApiResponse.ok(adminScheduleService.updateSchedule(scheduleId, request));
    }

    /* 회차 취소 */
    @PatchMapping("/schedules/{scheduleId}/cancel")
    public ApiResponse<AdminScheduleResponse> cancelSchedule(@PathVariable Long scheduleId) {
        return ApiResponse.ok(adminScheduleService.cancelSchedule(scheduleId));
    }
}