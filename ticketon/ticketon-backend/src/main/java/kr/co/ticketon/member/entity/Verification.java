package kr.co.ticketon.member.entity;

import java.time.Duration;
import java.time.LocalDateTime;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import kr.co.ticketon.global.util.HashUtil;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 이메일·문자 인증번호 (verification 테이블).
 *
 * - 대상(type + target)마다 진행 중인 행은 1개. 재전송하면 같은 행의 번호·만료시각을 바꾸고 resend_count 를 올린다.
 * - verification_code 에는 원문이 아니라 SHA-256 해시를 저장한다.
 * - 인증 성공 후 가입·변경을 마치면 행을 삭제해 같은 인증을 다시 쓰지 못하게 한다.
 */
@Entity
@Table(name = "verification")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Verification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "verification_id")
    private Long id;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "verification_type", nullable = false, length = 20)
    private VerificationType verificationType;

    @Column(name = "verification_target", nullable = false, length = 255)
    private String verificationTarget;

    @Column(name = "verification_code", nullable = false, length = 255)
    private String verificationCode;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @Column(name = "verified_at")
    private LocalDateTime verifiedAt;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "resend_count", nullable = false)
    private int resendCount;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public Verification(VerificationType verificationType, String verificationTarget, String codeHash,
                        LocalDateTime expiresAt) {
        this.verificationType = verificationType;
        this.verificationTarget = verificationTarget;
        this.verificationCode = codeHash;
        this.expiresAt = expiresAt;
        this.attemptCount = 0;
        this.resendCount = 0;
    }

    public boolean isExpired(LocalDateTime now) {
        return !now.isBefore(expiresAt);
    }

    public boolean isVerified() {
        return verifiedAt != null;
    }

    /** 인증 성공 후 validity 안에 있는지 (가입·변경에 쓸 수 있는지) */
    public boolean isVerifiedWithin(LocalDateTime now, Duration validity) {
        return verifiedAt != null && now.isBefore(verifiedAt.plus(validity));
    }

    /** 아직 인증 전이고, 처음 보낸 지 window 가 지나지 않았으면 같은 행으로 재전송 */
    public boolean isResendableWithin(LocalDateTime now, Duration window) {
        return verifiedAt == null && createdAt != null && now.isBefore(createdAt.plus(window));
    }

    public boolean matches(String codeHash) {
        return HashUtil.constantTimeEquals(verificationCode, codeHash);
    }

    public void resend(String newCodeHash, LocalDateTime newExpiresAt) {
        this.verificationCode = newCodeHash;
        this.expiresAt = newExpiresAt;
        this.attemptCount = 0;
        this.resendCount++;
    }

    public void increaseAttemptCount() {
        this.attemptCount++;
    }

    public void markVerified(LocalDateTime verifiedAt) {
        this.verifiedAt = verifiedAt;
    }
}
