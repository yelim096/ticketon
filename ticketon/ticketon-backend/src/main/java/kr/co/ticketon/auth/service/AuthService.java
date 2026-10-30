package kr.co.ticketon.auth.service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import kr.co.ticketon.member.service.MemberPointService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.servlet.http.HttpServletResponse;
import kr.co.ticketon.auth.captcha.CaptchaService;
import kr.co.ticketon.auth.token.TokenService;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.global.util.NormalizeUtil;
import kr.co.ticketon.member.dto.MemberDto;
import kr.co.ticketon.member.entity.Member;
import kr.co.ticketon.member.entity.VerificationType;
import kr.co.ticketon.member.repository.MemberRepository;
import lombok.RequiredArgsConstructor;

/**
 * 회원가입 · 로그인 · 비밀번호 재설정.
 * 요청 DTO 에서 role, status, pointBalance 등 회원이 바꾸면 안 되는 필드는 읽지 않는다.
 */
@Service
@RequiredArgsConstructor
public class AuthService {

    private static final String CAPTCHA_REQUIRED_KEY = "captchaRequired";

    /** 회원가입 축하 포인트 (화면의 "가입하면 200P 적립" 안내와 같은 값) */
    public static final long SIGNUP_POINT = 200L;

    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;
    private final VerificationService verificationService;
    private final TokenService tokenService;
    private final LoginAttemptService loginAttemptService;
    private final CaptchaService captchaService;
    private final MemberPointService memberPointService;

    /**
     * 회원가입 (아이디). 본인 확인은 이메일 인증 또는 문자 인증 중 하나.
     * 입력한 email / phone 은 각각 인증을 마쳐야 하고, 둘 다 비어 있으면 가입할 수 없다.
     *
     * @param request id, password, nickname + email 또는 phone
     */
    @Transactional
    public MemberDto signup(MemberDto request) {
        // 필수 동의: 이용약관 · 개인정보 수집·이용 · 만 14세 이상 (화면에서 막아도 서버에서 한 번 더 확인)
        if (!Boolean.TRUE.equals(request.getAgreeTerms())
                || !Boolean.TRUE.equals(request.getAgreePrivacy())
                || !Boolean.TRUE.equals(request.getAgreeAge())) {
            throw new BusinessException(ErrorCode.TERMS_AGREEMENT_REQUIRED);
        }
        String loginId = NormalizeUtil.loginId(request.getId());
        String email = NormalizeUtil.email(request.getEmail());
        String phone = NormalizeUtil.phone(request.getPhone());

        if (memberRepository.existsByLoginId(loginId)) {
            throw new BusinessException(ErrorCode.DUPLICATE_ID);
        }
        if (email == null && phone == null) {
            throw new BusinessException(ErrorCode.CONTACT_REQUIRED);
        }
        if (email != null) {
            if (memberRepository.existsByEmail(email)) {
                throw new BusinessException(ErrorCode.DUPLICATE_EMAIL);
            }
            verificationService.consumeVerified(VerificationType.EMAIL, email);
        }
        if (phone != null) {
            verificationService.consumeVerified(VerificationType.SMS, phone);
        }

        Member member = Member.create(
                loginId, email, passwordEncoder.encode(request.getPassword()), request.getNickname().trim(), phone);
        member.earnPoint(SIGNUP_POINT);
        // 동의 일시를 남긴다 (약관 개정 시 누가 언제 어떤 동의를 했는지 확인할 근거)
        member.agreeOnSignup(LocalDateTime.now(), Boolean.TRUE.equals(request.getMarketingAgreed()));
        applySignupAddress(member, request);
        Member saved = memberRepository.save(member);
        // 가입 축하 포인트도 이력(point_history)에 남긴다 → 마이페이지 포인트 내역의 첫 줄
        memberPointService.recordSignupBonus(saved.getId(), SIGNUP_POINT, saved.getPointBalance());
        return MemberDto.from(saved);
    }

    /**
     * 회원가입 주소(선택). 상세 주소·우편번호만 있고 기본 주소가 없으면 ADDRESS_REQUIRED.
     * (회원정보 수정의 MemberService.changeAddressIfSent 와 같은 규칙)
     */
    private static void applySignupAddress(Member member, MemberDto request) {
        String zipCode = trimToNull(request.getZipCode());
        String address = trimToNull(request.getAddress());
        String addressDetail = trimToNull(request.getAddressDetail());
        if (zipCode == null && address == null && addressDetail == null) {
            return;
        }
        if (address == null) {
            throw new BusinessException(ErrorCode.ADDRESS_REQUIRED);
        }
        member.changeAddress(zipCode, address, addressDetail);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    @Transactional(readOnly = true)
    public boolean isIdAvailable(String id) {
        return !memberRepository.existsByLoginId(NormalizeUtil.loginId(id));
    }

    /**
     * 로그인. 성공하면 토큰 쿠키를 응답에 싣는다.
     * 실패 시 응답 data 에 { "captchaRequired": true/false } 를 담아 프런트가 보안문자 표시 여부를 알 수 있게 한다.
     * 존재하지 않는 아이디, 틀린 비밀번호는 같은 오류(LOGIN_FAILED)로 응답한다.
     * 회원·관리자 모두 이 로그인 하나로 들어오고, 화면은 응답의 role 로 이동할 곳을 정한다.
     *
     * @param request       id, password
     * @param captchaId     보안문자가 필요할 때만 (X-Captcha-Id 헤더)
     * @param captchaAnswer 보안문자가 필요할 때만 (X-Captcha-Answer 헤더)
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public MemberDto login(MemberDto request, String captchaId, String captchaAnswer,
                           HttpServletResponse response) {
        String loginId = NormalizeUtil.loginId(request.getId());

        if (loginAttemptService.isCaptchaRequired(loginId)) {
            if (captchaId == null || captchaAnswer == null || captchaAnswer.isBlank()) {
                throw BusinessException.withData(ErrorCode.CAPTCHA_REQUIRED, Map.of(CAPTCHA_REQUIRED_KEY, true));
            }
            if (!captchaService.verify(captchaId, captchaAnswer)) {
                throw BusinessException.withData(ErrorCode.CAPTCHA_INVALID, Map.of(CAPTCHA_REQUIRED_KEY, true));
            }
        }

        Member member = memberRepository.findByLoginId(loginId)
                .filter(found -> !found.isWithdrawn())
                .orElse(null);

        if (member == null || !passwordEncoder.matches(request.getPassword(), member.getPassword())) {
            int failures = loginAttemptService.recordFailure(loginId);
            boolean captchaRequired = failures >= loginAttemptService.getCaptchaThreshold();
            throw BusinessException.withData(ErrorCode.LOGIN_FAILED, Map.of(CAPTCHA_REQUIRED_KEY, captchaRequired));
        }
        if (member.isSuspended()) {
            throw new BusinessException(ErrorCode.MEMBER_SUSPENDED);
        }
        if (member.isDormant()) {
            // 비밀번호는 맞았으므로 실패 횟수는 지우고, 휴면 해제에 쓸 연락처를 가려서 알려 준다 (토큰은 발급하지 않음)
            loginAttemptService.reset(loginId);
            throw BusinessException.withData(ErrorCode.ACCOUNT_DORMANT, dormantInfo(member));
        }

        loginAttemptService.reset(loginId);
        member.recordLogin(LocalDateTime.now());
        tokenService.login(member, response);
        return MemberDto.from(member);
    }

    /**
     * 휴면 해제: 아이디·비밀번호 + 가입할 때 등록한 이메일 또는 휴대폰 인증(목적 dormant-release) → ACTIVE 로 되돌리고 로그인.
     *
     * @param request id, password + email 또는 phone
     */
    @Transactional(noRollbackFor = BusinessException.class) // 비밀번호 실패 횟수는 남긴다
    public MemberDto releaseDormant(MemberDto request, HttpServletResponse response) {
        String loginId = NormalizeUtil.loginId(request.getId());
        String email = NormalizeUtil.email(request.getEmail());
        String phone = NormalizeUtil.phone(request.getPhone());
        if (email == null && phone == null) {
            throw new BusinessException(ErrorCode.CONTACT_REQUIRED);
        }

        VerificationType type = email != null ? VerificationType.EMAIL : VerificationType.SMS;
        String target = email != null ? email : phone;

        Member member = memberRepository.findByLoginId(loginId)
                .filter(found -> !found.isWithdrawn())
                .orElseThrow(() -> new BusinessException(ErrorCode.LOGIN_FAILED));
        String registered = email != null ? member.getEmail() : member.getPhone();
        if (registered == null || !registered.equals(target)) {
            throw new BusinessException(ErrorCode.RESET_INFO_MISMATCH);
        }
        // 인증번호 확인을 비밀번호보다 먼저 본다 → 등록된 연락처로 받은 번호 없이는 비밀번호를 맞혀 볼 수 없다
        verificationService.requireVerified(type, target);
        if (!passwordEncoder.matches(request.getPassword(), member.getPassword())) {
            loginAttemptService.recordFailure(loginId);
            throw new BusinessException(ErrorCode.LOGIN_FAILED);
        }
        if (!member.isDormant()) {
            throw new BusinessException(ErrorCode.NOT_DORMANT);
        }
        verificationService.consumeVerified(type, target);

        member.releaseDormant();
        loginAttemptService.reset(loginId);
        member.recordLogin(LocalDateTime.now());
        tokenService.login(member, response);
        return MemberDto.from(member);
    }

    /** 휴면 안내용: 어떤 연락처로 인증할 수 있는지만 가려서 보여 준다 */
    private static Map<String, Object> dormantInfo(Member member) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("dormant", true);
        data.put("maskedEmail", maskEmail(member.getEmail()));
        data.put("maskedPhone", maskPhone(member.getPhone()));
        data.put("dormantAt", member.getDormantAt());
        return data;
    }

    /** hong123@test.com → ho*****@test.com */
    static String maskEmail(String email) {
        if (email == null) {
            return null;
        }
        int at = email.indexOf('@');
        if (at <= 0) {
            return "***";
        }
        String local = email.substring(0, at);
        String visible = local.substring(0, Math.min(2, local.length()));
        return visible + "*".repeat(Math.max(3, local.length() - visible.length())) + email.substring(at);
    }

    /** 01012345678 → 010-****-5678 */
    static String maskPhone(String phone) {
        if (phone == null || phone.length() < 8) {
            return phone == null ? null : "***";
        }
        return phone.substring(0, 3) + "-****-" + phone.substring(phone.length() - 4);
    }

    /**
     * 비밀번호 찾기: 아이디 + (가입할 때 등록한 이메일 또는 휴대폰 번호) 인증 후 새 비밀번호 설정, 모든 기기 로그아웃.
     * 입력한 이메일·번호가 그 아이디의 정보와 다르면 RESET_INFO_MISMATCH.
     * 새 비밀번호가 지금 비밀번호와 같으면 SAME_PASSWORD (인증은 남겨 두어 다시 인증하지 않고 바로 다른 비밀번호로 재시도).
     *
     * @param request id, password(새 비밀번호) + email 또는 phone
     */
    @Transactional
    public void resetPassword(MemberDto request) {
        String loginId = NormalizeUtil.loginId(request.getId());
        String email = NormalizeUtil.email(request.getEmail());
        String phone = NormalizeUtil.phone(request.getPhone());
        if (email == null && phone == null) {
            throw new BusinessException(ErrorCode.CONTACT_REQUIRED);
        }

        Member member = memberRepository.findByLoginId(loginId)
                .filter(found -> found.isActive() || found.isDormant())
                .filter(found -> email != null ? email.equals(found.getEmail()) : phone.equals(found.getPhone()))
                .orElseThrow(() -> new BusinessException(ErrorCode.RESET_INFO_MISMATCH));

        VerificationType type = email != null ? VerificationType.EMAIL : VerificationType.SMS;
        String target = email != null ? email : phone;

        // 인증한 사람에게만 "현재 비밀번호와 같음"을 알려 준다 (인증 전에 알려 주면 비밀번호를 맞혀 볼 수 있음)
        verificationService.requireVerified(type, target);
        if (passwordEncoder.matches(request.getPassword(), member.getPassword())) {
            throw new BusinessException(ErrorCode.SAME_PASSWORD);
        }
        verificationService.consumeVerified(type, target);

        member.changePassword(passwordEncoder.encode(request.getPassword()));
        if (member.isDormant()) {
            member.releaseDormant(); // 등록된 연락처로 본인 인증을 마쳤으므로 휴면도 해제
        }
        tokenService.revokeAll(member.getId());
        loginAttemptService.reset(loginId);
    }
}
