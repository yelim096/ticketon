package kr.co.ticketon.support.controller;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import kr.co.ticketon.global.response.ApiResponse;
import kr.co.ticketon.support.dto.NoticeResponse;
import kr.co.ticketon.support.service.NoticeService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.web.PagedModel;
import org.springframework.web.bind.annotation.*;

/*
 * 공지사항 (사용자). SecurityConfig 의 공개 GET 목록(/api/notices/**)에 이미 들어 있어 로그인 없이 조회 가능
 */
@RestController
@RequestMapping("/api/notices")
@RequiredArgsConstructor
public class NoticeController {

    private final NoticeService noticeService;

    // 공지 목록
    @GetMapping
    public ApiResponse<PagedModel<NoticeResponse>> getNotices(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(50) int size) {
        return ApiResponse.ok(new PagedModel<>(noticeService.getNotices(page, size)));
    }

    // 공지 상세 (조회수 +1)
    @GetMapping("/{id}")
    public ApiResponse<NoticeResponse> getNotice(@PathVariable Long id) {
        return ApiResponse.ok(noticeService.getNotice(id));
    }
}