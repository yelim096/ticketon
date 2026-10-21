package kr.co.ticketon.support.dto;

import kr.co.ticketon.support.entity.Faq;
import kr.co.ticketon.support.entity.FaqStatus;

import java.time.LocalDateTime;

public record FaqResponse(
        Long id,
        String category,
        String question,
        String answer,
        int sortOrder,
        FaqStatus status,
        LocalDateTime createdAt
) {
    public static FaqResponse from(Faq faq) {
        return new FaqResponse(
                faq.getId(),
                faq.getCategory(),
                faq.getQuestion(),
                faq.getAnswer(),
                faq.getSortOrder(),
                faq.getStatus(),
                faq.getCreatedAt()
        );
    }
}
