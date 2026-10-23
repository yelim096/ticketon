package kr.co.ticketon.support.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;   // ← 추가

// 관리자가 답변할 때 받는 데이터
public record InquiryAnswerRequest(
        @NotBlank(message = "답변 내용을 입력해 주세요.")
        @Size(max = 5000, message = "답변은 5000자 이하로 입력해 주세요.")
        String answer
) {
}