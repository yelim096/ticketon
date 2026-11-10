package kr.co.ticketon.admin.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import kr.co.ticketon.admin.dto.AdminSeatBlockCreateRequest;
import kr.co.ticketon.admin.dto.AdminSeatBlockRequest;
import kr.co.ticketon.admin.dto.AdminSeatBlockResponse;
import kr.co.ticketon.admin.dto.AdminSeatStatusResponse;
import kr.co.ticketon.admin.service.AdminSeatStatusService;
import kr.co.ticketon.global.response.ApiResponse;
import kr.co.ticketon.global.security.MemberPrincipal;
import lombok.RequiredArgsConstructor;

/*
 * 관리자 회차 좌석 현황·판매 중지 API.
 * 회차 관리(AdminScheduleController)와 나눠 둬서 서로 고칠 때 충돌이 적게 한다
 */
@RestController
@RequestMapping("/api/admin/schedules/{scheduleId}/seats")
@RequiredArgsConstructor
public class AdminSeatStatusController {

    private final AdminSeatStatusService seatStatusService;

    /* 좌석 현황 (좌석 전체 + 상태 + 예매 번호 + 판매 중지 사유) */
    @GetMapping
    public ApiResponse<AdminSeatStatusResponse> getSeats(@PathVariable Long scheduleId) {
        return ApiResponse.ok(seatStatusService.getSeatStatus(scheduleId));
    }

    /* 판매 중지: 판매 가능 좌석 → BLOCKED (사유 필수, 중지한 관리자도 함께 저장) */
    @PostMapping("/block")
    public ApiResponse<AdminSeatBlockResponse> block(@AuthenticationPrincipal MemberPrincipal principal,
                                                     @PathVariable Long scheduleId,
                                                     @Valid @RequestBody AdminSeatBlockCreateRequest request) {
        return ApiResponse.ok(seatStatusService.block(
                scheduleId, request.scheduleSeatIds(), request.reason(), principal.getMemberId()));
    }

    /* 판매 재개: BLOCKED → 판매 가능 */
    @PostMapping("/unblock")
    public ApiResponse<AdminSeatBlockResponse> unblock(@PathVariable Long scheduleId,
                                                       @Valid @RequestBody AdminSeatBlockRequest request) {
        return ApiResponse.ok(seatStatusService.unblock(scheduleId, request.scheduleSeatIds()));
    }
}