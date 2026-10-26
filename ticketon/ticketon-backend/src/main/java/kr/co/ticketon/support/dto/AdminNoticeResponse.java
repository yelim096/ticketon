package kr.co.ticketon.support.dto;

import kr.co.ticketon.support.entity.Notice;
import kr.co.ticketon.support.entity.NoticeStatus;

import java.time.LocalDateTime;

/*
 * 관리자용 공지 (목록·상세 공통). 상태와 작성자 아이디까지 보여준다.
 */
public record AdminNoticeResponse(
        Long id,
        String title,
        String content,
        boolean pinned,
        NoticeStatus status,
        int viewCount,
        Long writerId,
        String writerLoginId,
        String writerNickname,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static AdminNoticeResponse from(Notice notice) {
        return new AdminNoticeResponse(
                notice.getId(),
                notice.getTitle(),
                notice.getContent(),
                notice.isPinned(),
                notice.getStatus(),
                notice.getViewCount(),
                notice.getMember().getId(),
                notice.getMember().getLoginId(),
                notice.getMember().getNickname(),
                notice.getCreatedAt(),
                notice.getUpdatedAt()
        );
    }
}