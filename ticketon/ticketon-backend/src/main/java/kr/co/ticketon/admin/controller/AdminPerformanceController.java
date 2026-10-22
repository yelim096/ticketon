package kr.co.ticketon.admin.controller;

import kr.co.ticketon.admin.dto.AdminPerformanceDetailResponse;
import kr.co.ticketon.admin.dto.AdminPerformanceResponse;
import kr.co.ticketon.admin.service.AdminPerformanceService;
import kr.co.ticketon.global.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.web.PagedModel;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/performances")
@RequiredArgsConstructor
public class AdminPerformanceController {

    private final AdminPerformanceService adminPerformanceService;

    @GetMapping
    public ApiResponse<PagedModel<AdminPerformanceResponse>> getPerformances(
            @RequestParam(defaultValue = "") String genre,
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(new PagedModel<>(adminPerformanceService.getPerformances(genre, q, page, size)));
    }

    // 공연 상세
    @GetMapping("/{id}")
    public ApiResponse<AdminPerformanceDetailResponse> getPerformance(@PathVariable String id) {
        return ApiResponse.ok(adminPerformanceService.getPerformance(id));
    }
}
