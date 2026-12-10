package kr.co.ticketon.auth.service;

import java.time.LocalDateTime;
import java.util.Map;

import kr.co.ticketon.coupon.service.CouponService;
import kr.co.ticketon.member.service.MemberPointService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import jakarta.servlet.http.HttpServletResponse;
import kr.co.ticketon.auth.captcha.CaptchaService;
import kr.co.ticketon.auth.token.TokenService;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.global.util.ClientIpUtil;
import kr.co.ticketon.global.util.NormalizeUtil;
import kr.co.ticketon.member.dto.MemberDto;
import kr.co.ticketon.member.entity.Member;
import kr.co.ticketon.member.entity.Role;
import kr.co.ticketon.member.entity.VerificationType;
import kr.co.ticketon.member.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 회원가입 · 로그인 · 비밀번호 재설정.
 * 요청 DTO 에서 role, status, pointBalance 등 회원이 바꾸면 안 되는 필드는 읽지 않는다.
 */
@Slf4j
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
    private final CouponService couponService;

    /**
     * 회원가입 (아이디). 본인 확인은 이메일 인증 또는 문자 인증 중 하나.
     * 입력한 email / phone 은 각각 인증을 마쳐야 하고, 둘 다 비어 있으면 가입할 수 없다.
     *
     * @param request id, password, name + email 또는 phone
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
            memberRepository.checkEmailAvailable(email); // 탈퇴 후 1년 보관 중인 이메일이면 따로 안내
            verificationService.consumeVerified(VerificationType.EMAIL, email);
        }
        if (phone != null) {
            memberRepository.checkPhoneAvailable(phone); // 인증 후 그사이 다른 사람이 같은 번호로 가입했을 수 있어 한 번 더
            verificationService.consumeVerified(VerificationType.SMS, phone);
        }

        Member member = Member.create(
                loginId, email, passwordEncoder.encode(request.getPassword()), request.getName().trim(), phone);
        member.earnPoint(SIGNUP_POINT);
        // 동의 일시를 남긴다 (약관 개정 시 누가 언제 어떤 동의를 했는지 확인할 근거)
        member.agreeOnSignup(LocalDateTime.now(), Boolean.TRUE.equals(request.getMarketingAgreed()));
        applySignupAddress(member, request);
        Member saved = memberRepository.save(member);

// 가입 축하 포인트도 이력(point_history)에 남긴다 → 마이페이지 포인트 내역의 첫 줄
        memberPointService.recordSignupBonus(
                saved.getId(),
                SIGNUP_POINT,
                saved.getPointBalance()
        );

// 회원가입 감사 쿠폰 자동 발급 (coupon_id = 2)
        couponService.issueSignupCoupon(2L, saved.getId());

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
     * 회원 로그인(POST /api/auth/login)과 관리자 로그인(POST /api/auth/admin/login)은 화면·주소가 따로다.
     * - 회원 로그인에 관리자 계정 → ADMIN_LOGIN_REQUIRED (비밀번호까지 맞았을 때만 알려 준다)
     * - 관리자 로그인에 일반 회원 계정 → 틀린 비밀번호와 같은 LOGIN_FAILED (실패 횟수에도 포함).
     *   관리자 화면에서는 회원 아이디가 있는지조차 알 수 없게 한다.
     *
     * @param request       id, password
     * @param captchaId     보안문자가 필요할 때만 (X-Captcha-Id 헤더)
     * @param captchaAnswer 보안문자가 필요할 때만 (X-Captcha-Answer 헤더)
     *
     * READ_COMMITTED: 로그인은 refresh_token 을 member_id 로 지운 뒤 INSERT 한다. 기본(REPEATABLE READ)에서는
     * 지울 행이 없어도 member_id 인덱스에 간격(gap) 잠금이 걸려, 인접한 회원끼리 동시에 로그인하면 서로의 INSERT 를 막아 데드락(409)이 난다.
     * READ_COMMITTED 는 이 간격 잠금을 걸지 않는다. (binlog_format=STATEMENT 인 DB 에서는 쓰기가 거부되므로 MIXED/ROW 여야 한다)
     */
    @Transactional(isolation = Isolation.READ_COMMITTED, noRollbackFor = BusinessException.class)
    public MemberDto login(MemberDto request, String captchaId, String captchaAnswer,
                           HttpServletResponse response) {
        return login(request, captchaId, captchaAnswer, false, response);
    }

    /**
     * @param adminLogin true = 관리자 로그인 화면에서 온 요청 (ADMIN 계정만 통과)
     */
    @Transactional(isolation = Isolation.READ_COMMITTED, noRollbackFor = BusinessException.class)
    public MemberDto login(MemberDto request, String captchaId, String captchaAnswer, boolean adminLogin,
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

 		// 없는 아이디도 비밀번호 비교(bcrypt)를 한 번 해서 응답 시간을 맞춘다
        // (없는 아이디만 빨리 실패하면 응답 시간으로 아이디가 있는지 알아낼 수 있다)
        String storedHash = member != null ? member.getPassword() : dummyHash();
        boolean passwordOk = passwordEncoder.matches(request.getPassword(), storedHash);
        boolean adminAccount = member != null && member.getRole() == Role.ADMIN;
        if (member == null || !passwordOk || (adminLogin && !adminAccount)) {
            int failures = loginAttemptService.recordFailure(loginId);
            boolean captchaRequired = failures >= loginAttemptService.getCaptchaThreshold();
            log.info("[AUDIT] 로그인 실패: id={}, failures={}, ip={}", loginId, failures, ClientIpUtil.current());
            throw BusinessException.withData(ErrorCode.LOGIN_FAILED, Map.of(CAPTCHA_REQUIRED_KEY, captchaRequired));
        }
        if (member.isSuspended()) {
            log.info("[AUDIT] 정지 회원 로그인 시도: memberId={}, ip={}", member.getId(), ClientIpUtil.current());
            throw new BusinessException(ErrorCode.MEMBER_SUSPENDED);
        }
        if (!adminLogin && adminAccount) {
            throw new BusinessException(ErrorCode.ADMIN_LOGIN_REQUIRED);
        }
        if (adminLogin) {
            log.info("[AUDIT] 관리자 로그인: memberId={}, ip={}", member.getId(), ClientIpUtil.current());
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
        log.info("[AUDIT] 비밀번호 재설정(찾기): memberId={}, via={}, ip={}", member.getId(), type, ClientIpUtil.current());
    }

    /** 응답 시간 맞추기용 bcrypt 해시 (처음 한 번만 만든다) */
    private volatile String dummyHash;

    private String dummyHash() {
        String hash = dummyHash;
        if (hash == null) {
            hash = passwordEncoder.encode("ticketon-timing-dummy");
            dummyHash = hash;
        }
        return hash;
    }
}
