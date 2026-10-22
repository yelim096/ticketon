package kr.co.ticketon.admin.controller;

import jakarta.validation.Valid;
import kr.co.ticketon.global.response.ApiResponse;
import kr.co.ticketon.support.dto.FaqRequest;
import kr.co.ticketon.support.dto.FaqResponse;
import kr.co.ticketon.support.service.FaqService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/faqs")
@RequiredArgsConstructor
public class AdminFaqController {

    private final FaqService faqService;

    // 전체 목록
    @GetMapping
    public ApiResponse<List<FaqResponse>> getAllFaqs() {
        return ApiResponse.ok(faqService.getAllFaqs());
    }

    // 1개 조회
    @GetMapping("/{id}")
    public ApiResponse<FaqResponse> getFaq(@PathVariable Long id) {
        return ApiResponse.ok(faqService.getFaq(id));
    }

    // 등록
    @PostMapping
    public ApiResponse<Long> createFaq(@Valid @RequestBody FaqRequest request) {
        return ApiResponse.ok(faqService.createFaq(request));
    }

    // 수정
    @PutMapping("/{id}")
    public ApiResponse<Void> updateFaq(@PathVariable Long id,
                                       @Valid @RequestBody FaqRequest request) {
        faqService.updateFaq(id, request);
        return ApiResponse.ok();
    }

    // 숨김
    @PatchMapping("/{id}/hide")
    public ApiResponse<Void> hideFaq(@PathVariable Long id) {
        faqService.hideFaq(id);
        return ApiResponse.ok();
    }

    // 다시 노출
    @PatchMapping("/{id}/show")
    public ApiResponse<Void> showFaq(@PathVariable Long id) {
        faqService.showFaq(id);
        return ApiResponse.ok();
    }
}