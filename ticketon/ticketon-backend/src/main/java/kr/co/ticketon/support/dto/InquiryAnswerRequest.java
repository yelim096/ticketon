package kr.co.ticketon.support.dto;

import jakarta.validation.constraints.NotBlank;

// 관리자가 답변할 때 받는 데이터
public record InquiryAnswerRequest(
        @NotBlank(message = "답변 내용을 입력해 주세요.")
        String answer
) {
}