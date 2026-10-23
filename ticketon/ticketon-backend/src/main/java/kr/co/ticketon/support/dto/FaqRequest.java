package kr.co.ticketon.support.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import kr.co.ticketon.support.entity.Faq;

public record FaqRequest(
        @NotBlank(message = "카테고리는 필수입니다.")
        @Size(max = 50, message = "카테고리는 50자 이하로 입력해 주세요.")
        String category,    // 카테고리 (예: "예매")

        @NotBlank(message = "질문은 필수입니다.")
        @Size(max = 500, message = "질문은 500자 이하로 입력해 주세요.")
        String question,    // 질문

        @NotBlank(message = "답변은 필수입니다.")
        @Size(max = 5000, message = "답변은 5000자 이하로 입력해 주세요.")   // ← 추가
        String answer,      // 답변

        @Min(value = 0, message = "정렬 순서는 0 이상이어야 합니다.")
        int sortOrder
) {
    public FaqRequest {
        category = trim(category);
        question = trim(question);
        answer = trim(answer);
    }

    // null이 들어와도 NullPointerException이 나지 않게 처리
    private static String trim(String value) {
        return value == null ? null : value.trim();
    }

    public Faq toEntity() {
        return Faq.builder()
                .category(category)
                .question(question)
                .answer(answer)
                .sortOrder(sortOrder)
                .build();
    }
}