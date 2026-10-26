package kr.co.ticketon.support.controller;

import jakarta.validation.Valid;

import kr.co.ticketon.global.response.ApiResponse;
import kr.co.ticketon.global.security.MemberPrincipal;
import kr.co.ticketon.support.dto.InquiryCreateRequest;
import kr.co.ticketon.support.dto.InquiryResponse;
import kr.co.ticketon.support.service.InquiryService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/inquiries")
@RequiredArgsConstructor
public class InquiryController {

    private final InquiryService inquiryService;

    // 문의 등록
    @PostMapping
    public ApiResponse<Long> createInquiry(@AuthenticationPrincipal MemberPrincipal principal,
                                           @Valid @RequestBody InquiryCreateRequest request) {
        return ApiResponse.ok(inquiryService.createInquiry(principal.getMemberId(), request));
    }

    // 내 문의 목록
    @GetMapping
    public ApiResponse<List<InquiryResponse>> getMyInquiries(@AuthenticationPrincipal MemberPrincipal principal) {
        return ApiResponse.ok(inquiryService.getMyInquiries(principal.getMemberId()));
    }

    // 내 문의 상세
    @GetMapping("/{id}")
    public ApiResponse<InquiryResponse> getMyInquiry(@AuthenticationPrincipal MemberPrincipal principal,
                                                     @PathVariable Long id) {
        return ApiResponse.ok(inquiryService.getMyInquiry(principal.getMemberId(), id));
    }

}