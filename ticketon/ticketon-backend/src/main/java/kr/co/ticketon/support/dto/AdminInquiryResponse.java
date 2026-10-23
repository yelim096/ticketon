package kr.co.ticketon.support.dto;

import kr.co.ticketon.support.entity.Inquiry;
import kr.co.ticketon.support.entity.InquiryStatus;

import java.time.LocalDateTime;

// 관리자에게 보내는 문의 데이터 (작성자 정보 포함)
public record AdminInquiryResponse(
        Long id,
        Long memberId,
        String loginId,
        String nickname,
        String email,
        String title,
        String content,
        InquiryStatus status,
        String answer,
        LocalDateTime answeredAt,
        LocalDateTime createdAt
) {
    public static AdminInquiryResponse from(Inquiry inquiry) {
        return new AdminInquiryResponse(
                inquiry.getId(),
                inquiry.getMember().getId(),
                inquiry.getMember().getLoginId(),
                inquiry.getMember().getNickname(),
                inquiry.getMember().getEmail(),
                inquiry.getTitle(),
                inquiry.getContent(),
                inquiry.getStatus(),
                inquiry.getAnswer(),
                inquiry.getAnsweredAt(),
                inquiry.getCreatedAt()
        );
    }
}