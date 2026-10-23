package kr.co.ticketon.support.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// 사용자가 문의 등록할 때 받는 데이터
public record InquiryCreateRequest(
        @NotBlank(message = "제목을 입력해 주세요.")
        @Size(max = 200, message = "제목은 200자 이하로 입력해 주세요.")
        String title,

        @NotBlank(message = "문의 내용을 입력해 주세요.")
        @Size(max = 5000, message = "문의 내용은 5000자 이하로 입력해 주세요.")
        String content
) {
}