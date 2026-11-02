package kr.co.ticketon.admin.controller;

import kr.co.ticketon.admin.dto.DashboardResponse;
import kr.co.ticketon.admin.service.AdminDashboardService;
import kr.co.ticketon.global.response.ApiResponse;
import kr.co.ticketon.admin.dto.AdminBadgeResponse;
import kr.co.ticketon.admin.dto.AdminOperationsResponse;
import kr.co.ticketon.admin.service.AdminOperationService;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/dashboard")
@RequiredArgsConstructor
public class AdminDashboardController {

    private final AdminDashboardService adminDashboardService;
    private final AdminOperationService adminOperationService;

    @GetMapping
    public ApiResponse<DashboardResponse> getDashboard() {
        return ApiResponse.ok(adminDashboardService.getDashboard());
    }

    /* 사이드바 알림 숫자: 답변 대기 문의 · 환불 대기. 예) GET /api/admin/dashboard/badges */
    @GetMapping("/badges")
    public ApiResponse<AdminBadgeResponse> getBadges() {
        return ApiResponse.ok(adminDashboardService.getBadges());
    }

    /* 오늘 운영: 오늘·내일 회차 판매율·입장률 + 처리할 일. 예) GET /api/admin/dashboard/operations */
    @GetMapping("/operations")
    public ApiResponse<AdminOperationsResponse> getOperations() {
        return ApiResponse.ok(adminOperationService.getOperations());
    }
}