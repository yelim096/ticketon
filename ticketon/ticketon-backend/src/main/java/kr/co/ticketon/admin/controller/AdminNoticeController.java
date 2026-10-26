package kr.co.ticketon.admin.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import kr.co.ticketon.global.response.ApiResponse;
import kr.co.ticketon.global.security.MemberPrincipal;
import kr.co.ticketon.support.dto.AdminNoticeResponse;
import kr.co.ticketon.support.dto.NoticeRequest;
import kr.co.ticketon.support.entity.NoticeStatus;
import kr.co.ticketon.support.service.NoticeService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.web.PagedModel;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/*
 * 관리자 공지사항 관리. /api/admin/** 는 SecurityConfig 에서 ADMIN 만 통과
 */
@RestController
@RequestMapping("/api/admin/notices")
@RequiredArgsConstructor
public class AdminNoticeController {

    private final NoticeService noticeService;

    // 목록 (숨김 포함, 상태·검색어 선택)
    @GetMapping
    public ApiResponse<PagedModel<AdminNoticeResponse>> getNotices(
            @RequestParam(required = false) NoticeStatus status,
            @RequestParam(defaultValue = "") @Size(max = 100) String q,   // 제목·내용
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size) {
        return ApiResponse.ok(new PagedModel<>(noticeService.getAdminNotices(status, q, page, size)));
    }

    // 상세
    @GetMapping("/{id}")
    public ApiResponse<AdminNoticeResponse> getNotice(@PathVariable Long id) {
        return ApiResponse.ok(noticeService.getAdminNotice(id));
    }

    // 등록 (작성자 = 로그인한 관리자)
    @PostMapping
    public ApiResponse<Long> createNotice(@AuthenticationPrincipal MemberPrincipal principal,
                                          @Valid @RequestBody NoticeRequest request) {
        return ApiResponse.ok(noticeService.createNotice(principal.getMemberId(), request));
    }

    // 수정
    @PutMapping("/{id}")
    public ApiResponse<Void> updateNotice(@PathVariable Long id, @Valid @RequestBody NoticeRequest request) {
        noticeService.updateNotice(id, request);
        return ApiResponse.ok();
    }

    // 숨김
    @PatchMapping("/{id}/hide")
    public ApiResponse<Void> hideNotice(@PathVariable Long id) {
        noticeService.hideNotice(id);
        return ApiResponse.ok();
    }

    // 다시 노출
    @PatchMapping("/{id}/show")
    public ApiResponse<Void> showNotice(@PathVariable Long id) {
        noticeService.showNotice(id);
        return ApiResponse.ok();
    }
}