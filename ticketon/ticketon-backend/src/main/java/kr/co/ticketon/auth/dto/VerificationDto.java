package kr.co.ticketon.auth.dto;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import kr.co.ticketon.global.util.ValidationPatterns;
import kr.co.ticketon.member.entity.Verification;
import kr.co.ticketon.member.entity.VerificationType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * verification 테이블 DTO. 필드는 테이블 컬럼과 1:1.
 *
 * | 컬럼                | 필드               | 비고                                              |
 * |---------------------|--------------------|---------------------------------------------------|
 * | verification_id     | verificationId     | 응답 전용                                         |
 * | verification_type   | verificationType   | EMAIL / SMS                                       |
 * | verification_target | verificationTarget | 이메일 또는 휴대폰 번호                           |
 * | verification_code   | verificationCode   | 확인 요청 때만 받음, 응답 JSON 에는 나가지 않음   |
 * | expires_at          | expiresAt          | 응답 전용 (남은 시간 타이머용)                    |
 * | verified_at         | verifiedAt         | 응답 전용                                         |
 * | attempt_count       | attemptCount       | 응답 전용                                         |
 * | resend_count        | resendCount        | 응답 전용                                         |
 * | created_at          | createdAt          | 응답 전용                                         |
 *
 * 검증 그룹
 *   Send    발송: verificationType, verificationTarget
 *   Confirm 확인: verificationType, verificationTarget, verificationCode
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VerificationDto {

    /** 검증 그룹 */
    public interface Send {
    }

    public interface Confirm {
    }

    private Long verificationId;

    @NotNull(groups = {Send.class, Confirm.class}, message = "{validation.verification.type.required}")
    private VerificationType verificationType;

    @NotBlank(groups = {Send.class, Confirm.class}, message = "{validation.verification.target.required}")
    @Size(max = 100, groups = {Send.class, Confirm.class}, message = "{validation.verification.target.size}")
    private String verificationTarget;

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @NotBlank(groups = Confirm.class, message = "{validation.verification.code.required}")
    @Pattern(regexp = ValidationPatterns.VERIFICATION_CODE, groups = Confirm.class,
            message = "{validation.verification.code.pattern}")
    private String verificationCode;

    private LocalDateTime expiresAt;

    private LocalDateTime verifiedAt;

    private Integer attemptCount;

    private Integer resendCount;

    private LocalDateTime createdAt;

    /** 엔티티 → 응답 DTO (인증번호 해시 제외) */
    public static VerificationDto from(Verification verification) {
        return VerificationDto.builder()
                .verificationId(verification.getId())
                .verificationType(verification.getVerificationType())
                .verificationTarget(verification.getVerificationTarget())
                .expiresAt(verification.getExpiresAt())
                .verifiedAt(verification.getVerifiedAt())
                .attemptCount(verification.getAttemptCount())
                .resendCount(verification.getResendCount())
                .createdAt(verification.getCreatedAt())
                .build();
    }
}
