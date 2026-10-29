package kr.co.ticketon.admin.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import kr.co.ticketon.admin.dto.AdminMemberSummaryResponse;
import kr.co.ticketon.admin.service.AdminMemberSummaryService;
import kr.co.ticketon.global.response.ApiResponse;
import lombok.RequiredArgsConstructor;

/*
 * 회원 상세 요약 카드 (회원 상세 화면 오른쪽 위).
 * 회원 정보·수정은 예림 님 /api/admin/members/{id} 그대로, 여기는 숫자 요약만 따로 둔다
 */
@RestController
@RequestMapping("/api/admin/members/{memberId}/summary")
@RequiredArgsConstructor
public class AdminMemberSummaryController {

    private final AdminMemberSummaryService adminMemberSummaryService;

    /* 예) GET /api/admin/members/3/summary */
    @GetMapping
    public ApiResponse<AdminMemberSummaryResponse> getSummary(@PathVariable Long memberId) {
        return ApiResponse.ok(adminMemberSummaryService.getSummary(memberId));
    }
}