package kr.co.ticketon.admin.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import kr.co.ticketon.admin.dto.AdminMemberPointResponse;
import kr.co.ticketon.admin.dto.AdminPointHistoryResponse;
import kr.co.ticketon.admin.dto.AdminPointRequest;
import kr.co.ticketon.admin.service.AdminPointService;
import kr.co.ticketon.global.response.ApiResponse;
import lombok.RequiredArgsConstructor;

/*
 * 관리자 회원 포인트.
 * 회원 관리(/api/admin/members/{id})는 곽예림 님 MemberController 이고,
 * 포인트는 그 아래 /points 주소만 따로 이 컨트롤러가 맡는다. (/api/admin/** 는 SecurityConfig 에서 ADMIN 만)
 */
@RestController
@RequestMapping("/api/admin/members/{memberId}/points")
@RequiredArgsConstructor
public class AdminPointController {

    private final AdminPointService adminPointService;

    /* 잔액 + 이력. 예) GET /api/admin/members/3/points?page=0&size=5 */
    @GetMapping
    public ApiResponse<AdminMemberPointResponse> getPoints(
            @PathVariable Long memberId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "5") @Min(1) @Max(50) int size) {
        return ApiResponse.ok(adminPointService.getPoints(memberId, page, size));
    }

    /* 지급. 예) POST /api/admin/members/3/points/grant { "amount": 1000, "reason": "이벤트 당첨" } */
    @PostMapping("/grant")
    public ApiResponse<AdminPointHistoryResponse> grant(@PathVariable Long memberId,
                                                        @Valid @RequestBody AdminPointRequest request) {
        return ApiResponse.ok(adminPointService.grant(memberId, request));
    }

    /* 회수. 예) POST /api/admin/members/3/points/revoke { "amount": 1000, "reason": "중복 지급 회수" } */
    @PostMapping("/revoke")
    public ApiResponse<AdminPointHistoryResponse> revoke(@PathVariable Long memberId,
                                                         @Valid @RequestBody AdminPointRequest request) {
        return ApiResponse.ok(adminPointService.revoke(memberId, request));
    }
}