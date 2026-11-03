package kr.co.ticketon.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import kr.co.ticketon.auth.captcha.CaptchaService;
import kr.co.ticketon.auth.token.TokenService;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.member.dto.MemberDto;
import kr.co.ticketon.member.entity.Member;
import kr.co.ticketon.member.entity.MemberStatus;
import kr.co.ticketon.member.entity.Role;
import kr.co.ticketon.member.repository.MemberRepository;
import kr.co.ticketon.member.service.MemberPointService;

/** 로그인: 실패 기록 · 응답 시간 맞추기 · 정지 회원 · 성공 시 초기화 */
@ExtendWith(MockitoExtension.class)
class AuthServiceLoginTest {

    @Mock MemberRepository memberRepository;
    @Mock VerificationService verificationService;
    @Mock TokenService tokenService;
    @Mock LoginAttemptService loginAttemptService;
    @Mock CaptchaService captchaService;
    @Mock MemberPointService memberPointService;

    private PasswordEncoder passwordEncoder;
    private AuthService service;

    @BeforeEach
    void setUp() {
        passwordEncoder = spy(new BCryptPasswordEncoder(4));   // 테스트는 빠르게 (강도 4)
        service = new AuthService(memberRepository, passwordEncoder, verificationService, tokenService,
                loginAttemptService, captchaService, memberPointService);
    }

    @Test
    void unknownIdStillComparesPasswordAndCountsFailure() {
        when(memberRepository.findByLoginId("ghost")).thenReturn(Optional.empty());
        when(loginAttemptService.recordFailure("ghost")).thenReturn(1);
        when(loginAttemptService.getCaptchaThreshold()).thenReturn(5);

        BusinessException e = assertThrows(BusinessException.class, () -> login("ghost", "Wrong123!"));

        assertEquals(ErrorCode.LOGIN_FAILED, e.getErrorCode());
        verify(passwordEncoder).matches(eq("Wrong123!"), anyString());   // 없는 아이디도 bcrypt 비교
        verify(tokenService, never()).login(any(), any());
    }

    @Test
    void wrongPasswordCountsFailure() {
        when(memberRepository.findByLoginId("fan1")).thenReturn(Optional.of(member(MemberStatus.ACTIVE)));
        when(loginAttemptService.recordFailure("fan1")).thenReturn(5);
        when(loginAttemptService.getCaptchaThreshold()).thenReturn(5);

        BusinessException e = assertThrows(BusinessException.class, () -> login("fan1", "Wrong123!"));

        assertEquals(ErrorCode.LOGIN_FAILED, e.getErrorCode());
        verify(tokenService, never()).login(any(), any());
    }

    @Test
    void suspendedMemberCannotLogin() {
        when(memberRepository.findByLoginId("fan1")).thenReturn(Optional.of(member(MemberStatus.SUSPENDED)));

        BusinessException e = assertThrows(BusinessException.class, () -> login("fan1", "Right123!"));

        assertEquals(ErrorCode.MEMBER_SUSPENDED, e.getErrorCode());
        verify(tokenService, never()).login(any(), any());
    }

    @Test
    void successResetsFailuresAndIssuesTokens() {
        Member member = member(MemberStatus.ACTIVE);
        when(memberRepository.findByLoginId("fan1")).thenReturn(Optional.of(member));

        login(" FAN1 ", "Right123!");   // 아이디는 앞뒤 공백 제거 + 소문자

        verify(loginAttemptService).reset("fan1");
        verify(tokenService).login(eq(member), any());
    }

    private MemberDto login(String id, String password) {
        MemberDto request = MemberDto.builder().id(id).password(password).build();
        return service.login(request, null, null, new MockHttpServletResponse());
    }

    private Member member(MemberStatus status) {
        Member member = Member.create("fan1", "fan1@test.com", passwordEncoder.encode("Right123!"), "팬1", null);
        member.changeByAdmin("팬1", Role.USER, status);
        return member;
    }
}
