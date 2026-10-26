package kr.co.ticketon.support.dto;

import kr.co.ticketon.support.entity.Notice;

import java.time.LocalDateTime;

/*
 * 사용자용 공지 (목록·상세 공통). 작성자는 닉네임만 보여준다.
 */
public record NoticeResponse(
        Long id,
        String title,
        String content,
        boolean pinned,
        int viewCount,
        String writer,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static NoticeResponse from(Notice notice) {
        return new NoticeResponse(
                notice.getId(),
                notice.getTitle(),
                notice.getContent(),
                notice.isPinned(),
                notice.getViewCount(),
                notice.getMember().getNickname(),
                notice.getCreatedAt(),
                notice.getUpdatedAt()
        );
    }
}