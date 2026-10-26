package kr.co.ticketon.admin.controller;

import kr.co.ticketon.admin.dto.AdminSalesStatsResponse;
import kr.co.ticketon.admin.constant.AdminStatsUnit;
import kr.co.ticketon.admin.service.AdminSalesStatsService;
import kr.co.ticketon.global.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/admin/stats")
@RequiredArgsConstructor
public class AdminStatsController {

    private final AdminSalesStatsService adminSalesStatsService;

    /*
     * 매출·통계
     * 예) /api/admin/stats/sales?from=2026-10-01&to=2026-10-26&unit=DAY&top=5
     * 파라미터를 다 비우면 최근 7일·일별·상위 5개
     */
    @GetMapping("/sales")
    public ApiResponse<AdminSalesStatsResponse> getSalesStats(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) AdminStatsUnit unit,
            @RequestParam(defaultValue = "5") int top) {
        return ApiResponse.ok(adminSalesStatsService.getSalesStats(from, to, unit, top));
    }
}