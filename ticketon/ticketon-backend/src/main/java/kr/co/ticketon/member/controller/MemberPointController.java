package kr.co.ticketon.member.controller;

import java.time.LocalDate;

import kr.co.ticketon.member.dto.MemberPointResponse;
import kr.co.ticketon.member.service.MemberPointService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import kr.co.ticketon.global.response.ApiResponse;
import kr.co.ticketon.global.security.MemberPrincipal;
import lombok.RequiredArgsConstructor;

/**
 * 내 포인트 API (로그인 필요)
 * GET /api/members/me/points?page=0&size=10 → 잔액 + 적립·사용·복구 이력
 * 기간: &from=2026-08-01&to=2026-10-31 (둘 다 선택, to 는 그날 포함)
 * 마이페이지에서 "예매 취소 후 포인트가 돌아왔는지"를 회원이 직접 확인할 수 있게 한다.
 */
@RestController
@RequestMapping("/api/members/me/points")
@RequiredArgsConstructor
public class MemberPointController {

    private final MemberPointService memberPointService;

    @GetMapping
    public ApiResponse<MemberPointResponse> getMyPoints(
            @AuthenticationPrincipal MemberPrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.ok(memberPointService.getMyPoints(principal.getMemberId(), page, size, from, to));
    }
}
