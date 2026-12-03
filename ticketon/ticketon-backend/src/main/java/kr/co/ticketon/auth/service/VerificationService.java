package kr.co.ticketon.auth.service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import kr.co.ticketon.auth.dto.VerificationDto;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.global.util.HashUtil;
import kr.co.ticketon.global.util.NormalizeUtil;
import kr.co.ticketon.global.util.RandomUtil;
import kr.co.ticketon.global.util.ValidationPatterns;
import kr.co.ticketon.member.entity.Member;
import kr.co.ticketon.member.entity.MemberStatus;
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
     * password-reset : 비밀번호 찾기 (EMAIL: 가입된 이메일 / SMS: 정상 회원이 쓰는 번호여야 함)
     * phone-change   : 회원정보 수정에서 전화번호 등록·변경 (SMS 만)
     * email-change   : 회원정보 수정에서 이메일 등록·변경 (EMAIL 만, 이미 가입된 이메일이면 거절)
     */
    public enum Purpose {
        SIGNUP("signup"),
        PASSWORD_RESET("password-reset"),
        PHONE_CHANGE("phone-change"),
        EMAIL_CHANGE("email-change");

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
                case PASSWORD_RESET -> true;
                case PHONE_CHANGE -> type == VerificationType.SMS;
                case EMAIL_CHANGE -> type == VerificationType.EMAIL;
            };
        }
    }

    private static final int CODE_LENGTH = 6;
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern PHONE_PATTERN = Pattern.compile(ValidationPatterns.PHONE_DIGITS);

    private final VerificationRepository verificationRepository;
    private final MemberRepository memberRepository;
    private final VerificationCodeDelivery codeDelivery;


    /** 서버 시작 시 발송 모드를 알려준다. (메일이 안 올 때 가장 먼저 확인) */
    @EventListener(ApplicationReadyEvent.class)
    public void logMode() {
        log.info("[인증번호 발송 모드] 실제 발송 (Gmail SMTP / 솔라피)");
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

    /** 서버 전체 하루 문자 발송 상한 (app.rate-limit.sms-daily-limit, 0 = 제한 없음) — 문자 요금 폭탄 방지 */
    @Value("${app.rate-limit.sms-daily-limit:0}")
    private int smsDailyLimit;
    private LocalDate smsCountDate;   // 아래 횟수를 세는 날짜 (한국 시간)
    private int smsCountToday;        // 오늘 보낸 문자 수 (서버 메모리, 재시작하면 0부터)

    /**
     * 인증번호 발송 (재전송 포함).
     *
     * @param request verificationType, verificationTarget
     * @return 저장된 인증 행 (expiresAt 으로 남은 시간 표시, 재전송은 응답 시각부터 resendCooldown 후 가능)
     */
    @Transactional
    public VerificationDto send(Purpose purpose, VerificationDto request) {
        return send(purpose, request, null);
    }

    /**
     * 인증번호 발송 (비밀번호 찾기에서 아이디를 함께 받는 경우).
     *
     * @param loginId 비밀번호 찾기의 아이디 (없으면 null) — 그 아이디에 등록된 이메일·휴대폰인지 확인한다
     */
    @Transactional
    public VerificationDto send(Purpose purpose, VerificationDto request, String loginId) {
        VerificationType type = request.getVerificationType();
        String target = normalizeTarget(type, request.getVerificationTarget());
        validatePurpose(purpose, type, target, loginId);

        LocalDateTime now = LocalDateTime.now();
        String code = RandomUtil.numericCode(CODE_LENGTH);
        String codeHash = hashOf(type, target, code);
        LocalDateTime expiresAt = now.plus(codeValidity);

        // 행을 잠그고 조회: 동시에 여러 번 눌러도 대기시간·재전송 횟수 검사가 한 번씩 차례로 적용된다
        Verification verification = verificationRepository
                .findFirstByVerificationTypeAndVerificationTargetOrderByIdDesc(type, target)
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

        // 행을 잠그고 조회: 틀린 번호를 동시에 여러 번 보내도 실패 횟수가 빠짐없이 올라간다
        // (잠그지 않으면 같은 횟수를 읽고 각자 +1 해서, 최대 입력 횟수보다 많이 시도할 수 있다)
        Verification verification = verificationRepository
                .findFirstByVerificationTypeAndVerificationTargetOrderByIdDesc(type, target)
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
        // 행을 잠그고 확인: 같은 인증으로 동시에 두 번 가입·변경하면 두 번째 요청은 첫 요청이 지운 뒤라 실패한다
        LocalDateTime now = LocalDateTime.now();
        boolean verified = verificationRepository
                .findFirstByVerificationTypeAndVerificationTargetOrderByIdDesc(type, normalizedTarget)
                .map(v -> v.isVerifiedWithin(now, verifiedValidity))
                .orElse(false);
        if (!verified) {
            throw new BusinessException(type == VerificationType.EMAIL
                    ? ErrorCode.EMAIL_VERIFICATION_REQUIRED
                    : ErrorCode.PHONE_VERIFICATION_REQUIRED);
        }
        verificationRepository.deleteAllByTypeAndTarget(type, normalizedTarget);
    }

    /**
     * 인증을 마쳤는지(verifiedValidity 이내)만 확인한다. 행은 지우지 않으므로 이후 consumeVerified 로 사용 처리한다.
     * (비밀번호 찾기에서 "현재 비밀번호와 같음"을 알려 줄 때, 인증한 사람에게만 알려 주고 다시 인증하지 않게 하려고 사용)
     */
    @Transactional
    public void requireVerified(VerificationType type, String normalizedTarget) {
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
    }

    /** 만료 후 하루 지난 인증 행 정리. 매일 04:00 CleanupScheduler 가 서버 한 대에서만 부른다 */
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

    private void validatePurpose(Purpose purpose, VerificationType type, String target, String loginId) {
        if (!purpose.supports(type)) {
            throw new BusinessException(ErrorCode.VERIFICATION_PURPOSE_MISMATCH);
        }
        if ((purpose == Purpose.SIGNUP || purpose == Purpose.EMAIL_CHANGE)
                && type == VerificationType.EMAIL) {
            memberRepository.checkEmailAvailable(target); // 탈퇴 후 1년 보관 중인 이메일이면 따로 안내
        }
        // 이미 쓰고 있는 번호면 문자를 보내기 전에 막는다 (문자 요금도 아끼고, 인증까지 한 뒤에 거절되지 않게)
        if ((purpose == Purpose.SIGNUP || purpose == Purpose.PHONE_CHANGE)
                && type == VerificationType.SMS) {
            memberRepository.checkPhoneAvailable(target);
        }
        if (purpose == Purpose.PASSWORD_RESET) {
            if (loginId != null && !loginId.isBlank()) {
                validateResetTarget(NormalizeUtil.loginId(loginId), type, target);
                return;
            }
            boolean activeMember = type == VerificationType.EMAIL
                    ? memberRepository.findByEmail(target).map(Member::isActive).orElse(false)
                    : memberRepository.existsByPhoneAndStatus(target, MemberStatus.ACTIVE);
            if (!activeMember) {
                throw new BusinessException(ErrorCode.RESET_INFO_MISMATCH);
            }
        }
    }

    /**
     * 비밀번호 찾기: 아이디에 등록된 이메일·휴대폰과 입력값이 같은지 확인하고, 다르면 상황에 맞게 안내한다.
     * - 이메일을 골랐는데 그 아이디에 이메일이 없음(휴대폰으로 가입) → RESET_USE_PHONE
     * - 휴대폰을 골랐는데 그 아이디에 휴대폰이 없음(이메일로 가입)   → RESET_USE_EMAIL
     * - 아이디가 없거나, 등록된 값과 다름                           → RESET_INFO_MISMATCH
     */
    private void validateResetTarget(String loginId, VerificationType type, String target) {
        Member member = memberRepository.findByLoginId(loginId)
                .filter(Member::isActive)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESET_INFO_MISMATCH));
        String registered = type == VerificationType.EMAIL ? member.getEmail() : member.getPhone();
        if (registered == null) {
            throw new BusinessException(type == VerificationType.EMAIL
                    ? ErrorCode.RESET_USE_PHONE
                    : ErrorCode.RESET_USE_EMAIL);
        }
        if (!registered.equals(target)) {
            throw new BusinessException(ErrorCode.RESET_INFO_MISMATCH);
        }
    }

    /**
     * 인증번호 발송 예약. 실제 발송(Gmail SMTP·솔라피)은 DB 저장이 끝난(커밋) 뒤 별도 스레드에서 한다.
     * → 메일·문자 서버가 느려도 '인증번호 받기' 응답은 바로 나가고, 발송 실패는 VerificationCodeDelivery 가 재시도·기록한다.
     * 문자 하루 상한은 여기서 바로 확인한다 (넘으면 SMS_DAILY_LIMIT 응답).
     * 미리 센 1건은 커밋되지 않으면(롤백 등) 되돌린다 → 보내지도 않은 문자가 하루 상한을 깎지 않는다.
     */
    private void deliver(VerificationType type, String target, String code) {
        LocalDate smsReservedOn = type == VerificationType.SMS ? reserveSmsQuota() : null;
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            // 커밋 전에 보내면, 저장이 실패(롤백)했을 때 쓸 수 없는 번호가 사용자에게 가 버린다
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    requestDelivery(type, target, code);
                }

                @Override
                public void afterCompletion(int status) {
                    // 롤백(또는 커밋 결과를 알 수 없음)이면 afterCommit 이 불리지 않아 문자도 나가지 않았다
                    if (status != STATUS_COMMITTED && smsReservedOn != null) {
                        releaseSmsQuota(smsReservedOn);
                    }
                }
            });
        } else {
            requestDelivery(type, target, code);
        }
    }

    /**
     * 발송 스레드에 넘긴다. 커밋 뒤라 여기서 예외가 나도 저장은 이미 끝났으므로 응답은 정상으로 두고 로그만 남긴다.
     * (발송 풀이 가득 차면 AsyncConfig 의 CallerRunsPolicy 로 요청 스레드에서 직접 보내므로 보통은 예외가 나지 않는다.
     *  그래도 못 보냈다면 사용자는 재전송 대기시간 뒤 '다시 받기'로 새 번호를 받는다)
     */
    private void requestDelivery(VerificationType type, String target, String code) {
        try {
            codeDelivery.deliverAsync(type, target, code);
        } catch (RuntimeException e) {
            // 받는 사람 주소·번호는 개인정보라 로그에 남기지 않는다
            log.error("[AUDIT] 인증번호 발송 요청 실패 (저장은 완료, 응답은 정상): type={}, 원인={}", type, e.toString());
        }
    }

    /**
     * 오늘 문자 발송 한 건을 센다. 상한에 닿으면 SMS_DAILY_LIMIT (프런트는 이메일 인증을 안내)
     *
     * @return 센 날짜 (되돌릴 때 사용). 상한이 없으면(0) 세지 않으므로 null
     */
    private synchronized LocalDate reserveSmsQuota() {
        if (smsDailyLimit <= 0) {
            return null;
        }
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Seoul"));
        if (!today.equals(smsCountDate)) {
            smsCountDate = today;
            smsCountToday = 0;
        }
        if (smsCountToday >= smsDailyLimit) {
            log.warn("[AUDIT] 하루 문자 발송 상한({}건)에 도달해 발송을 막았습니다.", smsDailyLimit);
            throw new BusinessException(ErrorCode.SMS_DAILY_LIMIT);
        }
        smsCountToday++;
        return today;
    }

    /**
     * reserveSmsQuota 로 센 1건을 되돌린다 (저장이 롤백돼 문자를 보내지 않은 경우).
     * 그사이 날짜가 바뀌어 카운터가 이미 0부터 다시 세고 있으면 되돌리지 않는다.
     */
    private synchronized void releaseSmsQuota(LocalDate reservedOn) {
        if (reservedOn.equals(smsCountDate) && smsCountToday > 0) {
            smsCountToday--;
        }
    }

    /** 대상까지 섞어서 해시 (같은 번호라도 대상마다 해시가 다름) */
    private String hashOf(VerificationType type, String target, String code) {
        return HashUtil.sha256Hex(type.name() + ":" + target + ":" + code);
    }
}
