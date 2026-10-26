package kr.co.ticketon.admin.controller;

import kr.co.ticketon.admin.dto.AdminPerformanceDetailResponse;
import kr.co.ticketon.admin.dto.AdminPerformanceResponse;
import kr.co.ticketon.admin.service.AdminPerformanceService;
import kr.co.ticketon.global.response.ApiResponse;
import kr.co.ticketon.admin.dto.AdminPerformanceCreateRequest;

import lombok.RequiredArgsConstructor;
import org.springframework.data.web.PagedModel;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/admin/performances")
@RequiredArgsConstructor
public class AdminPerformanceController {

    private final AdminPerformanceService adminPerformanceService;

    @GetMapping
    public ApiResponse<PagedModel<AdminPerformanceResponse>> getPerformances(
            @RequestParam(defaultValue = "") String genre,
            @RequestParam(defaultValue = "") String state,
            @RequestParam(defaultValue = "") String q,
            // 기간: 2026-11-01 형식, 없으면 조건 무시
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size) {
        return ApiResponse.ok(new PagedModel<>(
                adminPerformanceService.getPerformances(genre, state, q, from, to, page, size)));
    }

    // 공연 상세
    @GetMapping("/{id}")
    public ApiResponse<AdminPerformanceDetailResponse> getPerformance(@PathVariable String id) {
        return ApiResponse.ok(adminPerformanceService.getPerformance(id));
    }

    // 공연 등록
    @PostMapping
    public ApiResponse<String> createPerformance(@Valid @RequestBody AdminPerformanceCreateRequest request) {
        return ApiResponse.ok(adminPerformanceService.createPerformance(request));
    }
}
