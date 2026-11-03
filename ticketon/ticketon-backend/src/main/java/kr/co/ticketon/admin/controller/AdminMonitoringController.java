package kr.co.ticketon.admin.controller;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import kr.co.ticketon.admin.dto.AdminSuspiciousResponse;
import kr.co.ticketon.admin.service.AdminSuspiciousService;
import kr.co.ticketon.global.response.ApiResponse;
import lombok.RequiredArgsConstructor;

/*
 * 관리자 모니터링 (의심 예매).
 * /api/admin/** 는 SecurityConfig 에서 ADMIN 만 들어올 수 있어서 따로 권한 검사를 하지 않는다
 */
@RestController
@RequestMapping("/api/admin/monitoring")
@RequiredArgsConstructor
public class AdminMonitoringController {

    private final AdminSuspiciousService adminSuspiciousService;

    /*
     * 의심 예매 회원 목록
     * 예) GET /api/admin/monitoring/suspicious?from=2026-10-27&to=2026-11-02
     * 파라미터를 비우면 최근 7일, 최대 31일까지
     */
    @GetMapping("/suspicious")
    public ApiResponse<AdminSuspiciousResponse> getSuspiciousMembers(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.ok(adminSuspiciousService.getSuspiciousMembers(from, to));
    }
}