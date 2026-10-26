package kr.co.ticketon.support.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import kr.co.ticketon.member.entity.Member;
import kr.co.ticketon.support.entity.Notice;

/*
 * 공지 등록·수정 요청 (관리자). 작성자는 요청에서 받지 않고 로그인 정보로 정한다.
 */
public record NoticeRequest(
        @NotBlank(message = "제목은 필수입니다.")
        @Size(max = 200, message = "제목은 200자 이하로 입력해 주세요.")
        String title,

        @NotBlank(message = "내용은 필수입니다.")
        @Size(max = 5000, message = "내용은 5000자 이하로 입력해 주세요.")
        String content,

        boolean pinned      // 상단 고정 (생략하면 false)
) {
    public NoticeRequest {
        title = trim(title);
        content = trim(content);
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }

    public Notice toEntity(Member writer) {
        return Notice.builder()
                .member(writer)
                .title(title)
                .content(content)
                .pinned(pinned)
                .build();
    }
}