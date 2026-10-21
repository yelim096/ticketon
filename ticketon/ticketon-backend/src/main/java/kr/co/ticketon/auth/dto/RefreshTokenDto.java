package kr.co.ticketon.auth.dto;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonIgnore;

import kr.co.ticketon.auth.token.RefreshToken;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * refresh_token 테이블 DTO. 필드는 테이블 컬럼과 1:1.
 *
 * | 컬럼             | 필드           | 비고                                  |
 * |------------------|----------------|---------------------------------------|
 * | refresh_token_id | refreshTokenId |                                       |
 * | member_id        | memberId       |                                       |
 * | token_value      | tokenValue     | 토큰 해시. JSON 으로는 절대 내보내지 않음 |
 * | expires_at       | expiresAt      |                                       |
 * | created_at       | createdAt      | 로그인(발급) 시각                     |
 *
 * 토큰 자체는 HttpOnly 쿠키로만 주고받는다. 이 DTO 는 회원의 로그인 기기 목록 조회
 * (관리자 강제 로그아웃 화면 등)에 쓴다. → TokenService.getActiveTokens()
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RefreshTokenDto {

    private Long refreshTokenId;

    private Long memberId;

    @JsonIgnore
    private String tokenValue;

    private LocalDateTime expiresAt;

    private LocalDateTime createdAt;

    public static RefreshTokenDto from(RefreshToken refreshToken) {
        return RefreshTokenDto.builder()
                .refreshTokenId(refreshToken.getId())
                .memberId(refreshToken.getMember().getId())
                .tokenValue(refreshToken.getTokenValue())
                .expiresAt(refreshToken.getExpiresAt())
                .createdAt(refreshToken.getCreatedAt())
                .build();
    }
}
