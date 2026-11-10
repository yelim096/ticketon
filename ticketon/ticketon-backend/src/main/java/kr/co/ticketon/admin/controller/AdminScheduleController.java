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
import kr.co.ticketon.admin.dto.AdminScheduleCancelPreview;
import kr.co.ticketon.admin.dto.AdminScheduleCancelRequest;
import kr.co.ticketon.admin.dto.AdminScheduleCancelResponse;
import kr.co.ticketon.admin.dto.AdminScheduleCreateRequest;
import kr.co.ticketon.admin.dto.AdminScheduleResponse;
import kr.co.ticketon.admin.dto.AdminScheduleUpdateRequest;
import kr.co.ticketon.admin.dto.AdminSeatPriceResponse;
import kr.co.ticketon.admin.service.AdminScheduleService;
import kr.co.ticketon.global.response.ApiResponse;
import kr.co.ticketon.admin.service.AdminScheduleBulkService;
import kr.co.ticketon.admin.service.AdminScheduleCancelService;
import kr.co.ticketon.admin.dto.AdminScheduleBulkRequest;
import kr.co.ticketon.admin.dto.AdminScheduleBulkResponse;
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
    private final AdminScheduleBulkService adminScheduleBulkService;
    private final AdminScheduleCancelService adminScheduleCancelService;

    /* 공연의 회차 목록 */
    @GetMapping("/performances/{performanceId}/schedules")
    public ApiResponse<List<AdminScheduleResponse>> getSchedules(@PathVariable String performanceId) {
        return ApiResponse.ok(adminScheduleService.getSchedules(performanceId));
    }

    /*
     * 회차 등록 폼용: 좌석 만들 홀 + 등급별 좌석 수 + 가격 안내에서 읽은 가격
     * 예) GET /api/admin/performances/PF123456/seat-prices
     */
    @GetMapping("/performances/{performanceId}/seat-prices")
    public ApiResponse<AdminSeatPriceResponse> getSeatPrices(@PathVariable String performanceId) {
        return ApiResponse.ok(adminScheduleService.getSeatPrices(performanceId));
    }

    /* 회차 등록 (좌석 등급별 가격 seatPrices 는 선택 — 비우면 공연 가격 안내에서 읽음) */
    @PostMapping("/performances/{performanceId}/schedules")
    public ApiResponse<AdminScheduleResponse> createSchedule(
            @PathVariable String performanceId,
            @Valid @RequestBody AdminScheduleCreateRequest request) {
        return ApiResponse.ok(adminScheduleService.createSchedule(performanceId, request));
    }

    /*
     * 회차 일괄 등록 (요일·시간 규칙). dryRun=true 면 저장하지 않고 미리보기만.
     * 문제가 있는 날은 건너뛰고 skipped 에 이유를 담는다 (전체 실패 아님)
     */
    @PostMapping("/performances/{performanceId}/schedules/bulk")
    public ApiResponse<AdminScheduleBulkResponse> createSchedulesBulk(
            @PathVariable String performanceId,
            @Valid @RequestBody AdminScheduleBulkRequest request) {
        return ApiResponse.ok(adminScheduleBulkService.create(performanceId, request));
    }

    /* 회차 시간 수정 */
    @PutMapping("/schedules/{scheduleId}")
    public ApiResponse<AdminScheduleResponse> updateSchedule(
            @PathVariable Long scheduleId,
            @Valid @RequestBody AdminScheduleUpdateRequest request) {
        return ApiResponse.ok(adminScheduleService.updateSchedule(scheduleId, request));
    }

    /*
     * 회차 취소 전 확인: 환불될 확정 예매 수·금액, 바로 취소될 결제 대기 예매 수, 이미 입장한 예매 수
     * 예) GET /api/admin/schedules/12/cancel-preview
     */
    @GetMapping("/schedules/{scheduleId}/cancel-preview")
    public ApiResponse<AdminScheduleCancelPreview> getCancelPreview(@PathVariable Long scheduleId) {
        return ApiResponse.ok(adminScheduleCancelService.preview(scheduleId));
    }

    /*
     * 예매가 있는 회차 취소 + 확정 예매 전액 환불. 이미 취소된 회차에 다시 부르면 남은 예매만 다시 환불
     * 예) POST /api/admin/schedules/12/cancel-with-refund  { "reason": "출연진 사정으로 공연 취소" }
     */
    @PostMapping("/schedules/{scheduleId}/cancel-with-refund")
    public ApiResponse<AdminScheduleCancelResponse> cancelWithRefund(
            @PathVariable Long scheduleId,
            @Valid @RequestBody AdminScheduleCancelRequest request) {
        return ApiResponse.ok(adminScheduleCancelService.cancelWithRefund(scheduleId, request));
    }

    /* 회차 취소 (예매·선점이 없을 때만 — 있으면 cancel-with-refund) */
    @PatchMapping("/schedules/{scheduleId}/cancel")
    public ApiResponse<AdminScheduleResponse> cancelSchedule(@PathVariable Long scheduleId) {
        return ApiResponse.ok(adminScheduleService.cancelSchedule(scheduleId));
    }

    /*
     * 회차 수정 폼용: 이 회차 좌석의 등급별 좌석 수 + 지금 가격
     * 예) GET /api/admin/schedules/12/seat-prices
     */
    @GetMapping("/schedules/{scheduleId}/seat-prices")
    public ApiResponse<AdminSeatPriceResponse> getScheduleSeatPrices(@PathVariable Long scheduleId) {
        return ApiResponse.ok(adminScheduleService.getScheduleSeatPrices(scheduleId));
    }
}