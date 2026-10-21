package kr.co.ticketon.auth.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.co.ticketon.auth.dto.VerificationDto;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.global.util.HashUtil;
import kr.co.ticketon.global.util.NormalizeUtil;
import kr.co.ticketon.global.util.RandomUtil;
import kr.co.ticketon.global.util.ValidationPatterns;
import kr.co.ticketon.member.entity.Member;
import kr.co.ticketon.member.entity.Verification;
import kr.co.ticketon.member.entity.VerificationType;
import kr.co.ticketon.member.repository.MemberRepository;
import kr.co.ticketon.member.repository.VerificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 이메일·문자 인증번호 발송 / 확인 / 사용.
 *
 * 흐름: send() → 사용자가 번호 입력 → confirm() → 가입·변경 시 consumeVerified() 로 확인 후 행 삭제
 *
 * - 대상(type + target)마다 진행 중인 행은 1개. 재전송하면 같은 행의 번호·만료시각을 바꾸고 resend_count 를 올린다.
 * - verification_code 에는 원문이 아니라 SHA-256 해시를 저장한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VerificationService {

    /**
     * 인증번호를 받는 목적. DB 에는 저장하지 않고 발송 전 검사에만 쓴다. URL 경로로 구분한다.
     *
     * signup         : 회원가입 (EMAIL: 이미 가입된 이메일이면 거절 / SMS: 전화번호 인증)
     * password-reset : 비밀번호 찾기 (EMAIL 만, 가입된 이메일이어야 함)
     * phone-change   : 회원정보 수정에서 전화번호 변경 (SMS 만)
     */
    public enum Purpose {
        SIGNUP("signup"),
        PASSWORD_RESET("password-reset"),
        PHONE_CHANGE("phone-change");

        private final String path;

        Purpose(String path) {
            this.path = path;
        }

        public static Purpose fromPath(String path) {
            for (Purpose purpose : values()) {
                if (purpose.path.equals(path)) {
                    return purpose;
                }
            }
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }

        boolean supports(VerificationType type) {
            return switch (this) {
                case SIGNUP -> true;
                case PASSWORD_RESET -> type == VerificationType.EMAIL;
                case PHONE_CHANGE -> type == VerificationType.SMS;
            };
        }
    }

    private static final int CODE_LENGTH = 6;
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern PHONE_PATTERN = Pattern.compile(ValidationPatterns.PHONE_DIGITS);

    private final VerificationRepository verificationRepository;
    private final MemberRepository memberRepository;
    private final EmailVerificationSender emailSender;
    private final SmsVerificationSender smsSender;

    /** true 면 실제로 보내지 않고 인증번호를 서버 로그에 출력 */
    @Value("${app.verification.mock}")
    private boolean mock;

    /** 서버 시작 시 발송 모드를 알려준다. (메일이 안 올 때 가장 먼저 확인) */
    @EventListener(ApplicationReadyEvent.class)
    public void logMode() {
        if (mock) {
            log.warn("[인증번호 발송 모드] MOCK — 메일·문자를 실제로 보내지 않고 인증번호를 이 콘솔에 출력합니다. "
                    + "실제 발송하려면 환경변수 VERIFICATION_MOCK=false");
        } else {
            log.info("[인증번호 발송 모드] 실제 발송 (Gmail SMTP / 솔라피)");
        }
    }

    /** 인증번호 유효시간 */
    @Value("${app.verification.code-validity}")
    private Duration codeValidity;

    /** 재전송 대기시간 */
    @Value("${app.verification.resend-cooldown}")
    private Duration resendCooldown;

    /** 재전송 횟수를 세는 기간 */
    @Value("${app.verification.send-window}")
    private Duration sendWindow;

    /** sendWindow 안에서 최대 재전송 횟수 */
    @Value("${app.verification.max-resend}")
    private int maxResend;

    /** 인증번호 최대 입력 실패 횟수 */
    @Value("${app.verification.max-attempts}")
    private int maxAttempts;

    /** 인증 성공 후 가입·변경을 마쳐야 하는 시간 */
    @Value("${app.verification.verified-validity}")
    private Duration verifiedValidity;

    /**
     * 인증번호 발송 (재전송 포함).
     *
     * @param request verificationType, verificationTarget
     * @return 저장된 인증 행 (expiresAt 으로 남은 시간 표시, 재전송은 응답 시각부터 resendCooldown 후 가능)
     */
    @Transactional
    public VerificationDto send(Purpose purpose, VerificationDto request) {
        VerificationType type = request.getVerificationType();
        String target = normalizeTarget(type, request.getVerificationTarget());
        validatePurpose(purpose, type, target);

        LocalDateTime now = LocalDateTime.now();
        String code = RandomUtil.numericCode(CODE_LENGTH);
        String codeHash = hashOf(type, target, code);
        LocalDateTime expiresAt = now.plus(codeValidity);

        Verification verification = verificationRepository
                .findTopByVerificationTypeAndVerificationTargetOrderByIdDesc(type, target)
                .orElse(null);

        if (verification != null && verification.isResendableWithin(now, sendWindow)) {
            // 같은 행으로 재전송: 대기시간·횟수 제한 확인
            LocalDateTime lastSentAt = verification.getExpiresAt().minus(codeValidity);
            LocalDateTime resendAvailableAt = lastSentAt.plus(resendCooldown);
            if (now.isBefore(resendAvailableAt)) {
                long waitSeconds = Math.max(1, Duration.between(now, resendAvailableAt).toSeconds());
                throw BusinessException.withArgs(ErrorCode.VERIFICATION_RESEND_TOO_SOON, waitSeconds);
            }
            if (verification.getResendCount() >= maxResend) {
                throw new BusinessException(ErrorCode.VERIFICATION_SEND_LIMIT);
            }
            verification.resend(codeHash, expiresAt);
        } else {
            // 첫 발송 또는 이전 인증이 끝난 경우: 이전 행 정리 후 새 행
            verificationRepository.deleteAllByTypeAndTarget(type, target);
            verification = verificationRepository.save(new Verification(type, target, codeHash, expiresAt));
        }

        deliver(type, target, code);
        return VerificationDto.from(verification);
    }

    /**
     * 인증번호 확인. 틀리면 실패 횟수를 올리고(롤백하지 않음) 남은 횟수를 메시지로 알려준다.
     *
     * @param request verificationType, verificationTarget, verificationCode
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public VerificationDto confirm(VerificationDto request) {
        VerificationType type = request.getVerificationType();
        String target = normalizeTarget(type, request.getVerificationTarget());
        LocalDateTime now = LocalDateTime.now();

        Verification verification = verificationRepository
                .findTopByVerificationTypeAndVerificationTargetOrderByIdDesc(type, target)
                .orElseThrow(() -> new BusinessException(ErrorCode.VERIFICATION_NOT_FOUND));

        if (verification.isVerified()) {
            return VerificationDto.from(verification); // 이미 인증됨 (중복 클릭)
        }
        if (verification.isExpired(now)) {
            throw new BusinessException(ErrorCode.VERIFICATION_EXPIRED);
        }
        if (verification.getAttemptCount() >= maxAttempts) {
            throw new BusinessException(ErrorCode.VERIFICATION_ATTEMPT_EXCEEDED);
        }
        if (!verification.matches(hashOf(type, target, request.getVerificationCode()))) {
            verification.increaseAttemptCount();
            int remaining = maxAttempts - verification.getAttemptCount();
            if (remaining <= 0) {
                throw new BusinessException(ErrorCode.VERIFICATION_ATTEMPT_EXCEEDED);
            }
            throw BusinessException.withArgs(ErrorCode.VERIFICATION_CODE_MISMATCH, remaining);
        }
        verification.markVerified(now);
        return VerificationDto.from(verification);
    }

    /**
     * 가입·변경 직전에 호출. 인증을 마쳤는지(verifiedValidity 이내) 확인하고 행을 지워 재사용을 막는다.
     *
     * @param normalizedTarget NormalizeUtil 로 정규화한 이메일 또는 전화번호
     */
    @Transactional
    public void consumeVerified(VerificationType type, String normalizedTarget) {
        LocalDateTime now = LocalDateTime.now();
        boolean verified = verificationRepository
                .findTopByVerificationTypeAndVerificationTargetOrderByIdDesc(type, normalizedTarget)
                .map(v -> v.isVerifiedWithin(now, verifiedValidity))
                .orElse(false);

        if (!verified) {
            throw new BusinessException(type == VerificationType.EMAIL
                    ? ErrorCode.EMAIL_VERIFICATION_REQUIRED
                    : ErrorCode.PHONE_VERIFICATION_REQUIRED);
        }
        verificationRepository.deleteAllByTypeAndTarget(type, normalizedTarget);
    }

    /** 매일 04:00 만료 후 하루 지난 인증 행 정리 */
    @Scheduled(cron = "0 0 4 * * *")
    @Transactional
    public void deleteExpired() {
        int deleted = verificationRepository.deleteExpiredBefore(LocalDateTime.now().minusDays(1));
        log.info("만료된 인증번호 {}건 삭제", deleted);
    }

    private String normalizeTarget(VerificationType type, String rawTarget) {
        if (type == VerificationType.EMAIL) {
            String email = NormalizeUtil.email(rawTarget);
            if (email == null || !EMAIL_PATTERN.matcher(email).matches()) {
                throw new BusinessException(ErrorCode.INVALID_VERIFICATION_TARGET);
            }
            return email;
        }
        String phone = NormalizeUtil.phone(rawTarget);
        if (phone == null || !PHONE_PATTERN.matcher(phone).matches()) {
            throw new BusinessException(ErrorCode.INVALID_VERIFICATION_TARGET);
        }
        return phone;
    }

    private void validatePurpose(Purpose purpose, VerificationType type, String target) {
        if (!purpose.supports(type)) {
            throw new BusinessException(ErrorCode.VERIFICATION_PURPOSE_MISMATCH);
        }
        if (purpose == Purpose.SIGNUP && type == VerificationType.EMAIL && memberRepository.existsByEmail(target)) {
            throw new BusinessException(ErrorCode.DUPLICATE_EMAIL);
        }
        if (purpose == Purpose.PASSWORD_RESET) {
            boolean activeMember = memberRepository.findByEmail(target).map(Member::isActive).orElse(false);
            if (!activeMember) {
                throw new BusinessException(ErrorCode.MEMBER_NOT_FOUND);
            }
        }
    }

    private void deliver(VerificationType type, String target, String code) {
        if (mock) {
            log.info("[MOCK 인증번호] type={}, target={}, code={}", type, target, code);
            return;
        }
        if (type == VerificationType.EMAIL) {
            emailSender.send(target, code);
        } else {
            smsSender.send(target, code);
        }
    }

    /** 대상까지 섞어서 해시 (같은 번호라도 대상마다 해시가 다름) */
    private String hashOf(VerificationType type, String target, String code) {
        return HashUtil.sha256Hex(type.name() + ":" + target + ":" + code);
    }
}
