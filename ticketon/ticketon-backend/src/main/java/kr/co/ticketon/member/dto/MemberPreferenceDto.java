package kr.co.ticketon.member.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import kr.co.ticketon.global.util.ValidationPatterns;
import kr.co.ticketon.member.preference.MemberPreference;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * member_preference 테이블 DTO. 필드는 테이블 컬럼과 1:1.
 *
 * | 컬럼                 | 필드               | 비고                                   |
 * |----------------------|--------------------|----------------------------------------|
 * | member_preference_id | memberPreferenceId | 응답 전용                              |
 * | member_id            | memberId           | 응답 전용 (요청에서는 로그인 회원으로 설정) |
 * | category             | category           | 요청·응답                              |
 * | created_at           | createdAt          | 응답 전용                              |
 *
 * 저장 요청 예) PUT /api/members/me/preferences  [ { "category": "MUSICAL" }, { "category": "CONCERT" } ]
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MemberPreferenceDto {

    private Long memberPreferenceId;

    private Long memberId;

    @NotBlank(message = "{validation.preference.category}")
    @Pattern(regexp = ValidationPatterns.CATEGORY, message = "{validation.preference.category}")
    private String category;

    private LocalDateTime createdAt;

    public static MemberPreferenceDto from(MemberPreference preference) {
        return MemberPreferenceDto.builder()
                .memberPreferenceId(preference.getId())
                .memberId(preference.getMember().getId())
                .category(preference.getCategory())
                .createdAt(preference.getCreatedAt())
                .build();
    }
}
