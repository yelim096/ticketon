package kr.co.ticketon.auth.token;

import java.time.LocalDateTime;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import kr.co.ticketon.global.util.HashUtil;
import kr.co.ticketon.member.entity.Member;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 리프레시 토큰 = 로그인 기록 (refresh_token 테이블).
 *
 * - 로그인 1번(브라우저 1개)마다 1행. refresh_token_id 가 JWT 의 sid(로그인 기록 번호)가 된다.
 * - token_value 에는 현재 유효한 리프레시 토큰의 SHA-256 해시(64자)를 저장한다.
 *   토큰을 재발급하면 같은 행의 해시만 바꾸므로, 이전 리프레시 토큰은 더 이상 쓸 수 없다.
 * - expires_at 은 로그인 시점에 정해지고 재발급해도 늘어나지 않는다. (최대 로그인 유지 기간)
 * - 로그아웃하면 그 행을, 비밀번호 변경·탈퇴·정지 시 회원의 모든 행을 지운다.
 *   행이 없어지면 같은 sid 를 가진 액세스 토큰도 즉시 거절된다. (TokenService.authenticate)
 */
@Entity
// indexes 는 문서화용 (ddl-auto=none 이라 DB 에 적용되지 않음). 실제 생성: sql/2026-12-auth-indexes.sql
@Table(name = "refresh_token", indexes = @Index(name = "idx_refresh_token_expires", columnList = "expires_at"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "refresh_token_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Column(name = "token_value", nullable = false, unique = true, length = 500)
    private String tokenValue;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /**
     * 새 로그인 기록. 토큰은 저장 후 생기는 ID(sid)가 있어야 만들 수 있으므로,
     * token_value 에는 임시 고유값을 넣어 두고 토큰 발급 후 changeTokenValue() 로 바꾼다.
     */
    public RefreshToken(Member member, LocalDateTime expiresAt) {
        this.member = member;
        this.tokenValue = "pending:" + UUID.randomUUID();
        this.expiresAt = expiresAt;
    }

    public boolean isExpired(LocalDateTime now) {
        return !now.isBefore(expiresAt);
    }

    /** 받은 토큰의 해시가 현재 저장된 해시와 같은지 (이미 교체된 옛 토큰이면 false) */
    public boolean matches(String tokenHash) {
        return HashUtil.constantTimeEquals(tokenValue, tokenHash);
    }

    public void changeTokenValue(String tokenHash) {
        this.tokenValue = tokenHash;
    }
}
