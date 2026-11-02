package kr.co.ticketon.admin.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import kr.co.ticketon.admin.dto.AdminBookingCompensationRequest;
import kr.co.ticketon.admin.dto.AdminPointHistoryResponse;
import kr.co.ticketon.admin.service.AdminBookingCompensationService;
import kr.co.ticketon.global.response.ApiResponse;
import lombok.RequiredArgsConstructor;

/*
 * 예매 건 보상 포인트 API (예매 관리 상세의 [보상 포인트 지급]).
 * 예매 관리(AdminBookingController)와 나눠 둬서 서로 고칠 때 충돌이 적게 한다
 */
@RestController
@RequestMapping("/api/admin/bookings/{bookingId}/compensations")
@RequiredArgsConstructor
public class AdminBookingCompensationController {

    private final AdminBookingCompensationService compensationService;

    /* 이 예매의 보상 지급 이력 */
    @GetMapping
    public ApiResponse<List<AdminPointHistoryResponse>> getCompensations(@PathVariable Long bookingId) {
        return ApiResponse.ok(compensationService.getCompensations(bookingId));
    }

    /* 보상 지급. 예) POST /api/admin/bookings/12/compensations { "amount": 5000, "reason": "좌석 파손", "additional": false } */
    @PostMapping
    public ApiResponse<AdminPointHistoryResponse> compensate(@PathVariable Long bookingId,
                                                             @Valid @RequestBody AdminBookingCompensationRequest request) {
        return ApiResponse.ok(compensationService.compensate(bookingId, request));
    }
}