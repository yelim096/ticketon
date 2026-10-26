package kr.co.ticketon.admin.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import kr.co.ticketon.global.response.ApiResponse;
import kr.co.ticketon.support.dto.AdminInquiryResponse;
import kr.co.ticketon.support.dto.InquiryAnswerRequest;
import kr.co.ticketon.support.entity.InquiryStatus;
import kr.co.ticketon.support.service.InquiryService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.web.PagedModel;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/inquiries")
@RequiredArgsConstructor
public class AdminInquiryController {

    private final InquiryService inquiryService;

    //문의 목록
    @GetMapping
    public ApiResponse<PagedModel<AdminInquiryResponse>> getInquiries(
            @RequestParam(required = false) InquiryStatus status,
            @RequestParam(defaultValue = "") @Size(max = 100) String q,   // 제목·내용·아이디·닉네임·이메일
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size) {
        return ApiResponse.ok(new PagedModel<>(inquiryService.getInquiries(status, q, page, size)));
    }

    //문의 상세
    @GetMapping("/{id}")
    public ApiResponse<AdminInquiryResponse> getInquiry(@PathVariable Long id) {
        return ApiResponse.ok(inquiryService.getInquiry(id));
    }

    //답변 등록 및 수정
    @PutMapping("/{id}/answer")
    public ApiResponse<Void> answerInquiry(@PathVariable Long id, @Valid @RequestBody InquiryAnswerRequest request) {
        inquiryService.answerInquiry(id, request);
        return ApiResponse.ok();
    }
}