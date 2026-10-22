package kr.co.ticketon.support.controller;

import kr.co.ticketon.global.response.ApiResponse;
import kr.co.ticketon.support.dto.FaqResponse;
import kr.co.ticketon.support.service.FaqService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/faqs")
@RequiredArgsConstructor
public class FaqController {

    private final FaqService faqService;

    // GET /api/faqs
    @GetMapping
    public ApiResponse<List<FaqResponse>> getFaqs() {
        return ApiResponse.ok(faqService.getActiveFaqs());
    }
}