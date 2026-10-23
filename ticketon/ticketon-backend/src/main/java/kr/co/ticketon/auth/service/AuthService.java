package kr.co.ticketon.auth.service;

import java.time.LocalDateTime;
import java.util.Map;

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

    /**
     * 회원가입 (아이디). 본인 확인은 이메일 인증 또는 문자 인증 중 하나.
     * 입력한 email / phone 은 각각 인증을 마쳐야 하고, 둘 다 비어 있으면 가입할 수 없다.
     *
     * @param request id, password, nickname + email 또는 phone
     */
    @Transactional
    public MemberDto signup(MemberDto request) {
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
        return MemberDto.from(memberRepository.save(member));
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

        loginAttemptService.reset(loginId);
        member.recordLogin(LocalDateTime.now());
        tokenService.login(member, response);
        return MemberDto.from(member);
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
                .filter(Member::isActive)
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
        tokenService.revokeAll(member.getId());
        loginAttemptService.reset(loginId);
    }
}
