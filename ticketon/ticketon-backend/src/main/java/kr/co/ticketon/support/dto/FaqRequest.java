package kr.co.ticketon.support.dto;

import kr.co.ticketon.support.entity.Faq;

public record FaqRequest(
        String category,    // 카테고리 (예: "예매")
        String question,    // 질문
        String answer,      // 답변
        int sortOrder
) {
    public Faq toEntity() {
        return Faq.builder()
                .category(category)
                .question(question)
                .answer(answer)
                .sortOrder(sortOrder)
                .build();
    }
}
