package kr.co.ticketon.support.dto;

import kr.co.ticketon.support.entity.Inquiry;
import kr.co.ticketon.support.entity.InquiryStatus;

import java.time.LocalDateTime;

// 사용자에게 보내는 문의 데이터
public record InquiryResponse(
        Long id,
        String title,
        String content,
        InquiryStatus status,
        String answer,
        LocalDateTime answeredAt,
        LocalDateTime createdAt
) {
    public static InquiryResponse from(Inquiry inquiry) {
        return new InquiryResponse(
                inquiry.getId(),
                inquiry.getTitle(),
                inquiry.getContent(),
                inquiry.getStatus(),
                inquiry.getAnswer(),
                inquiry.getAnsweredAt(),
                inquiry.getCreatedAt()
        );
    }
}