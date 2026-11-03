package kr.co.ticketon.auth.token;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.global.util.HashUtil;
import kr.co.ticketon.member.entity.Member;
import kr.co.ticketon.member.entity.MemberStatus;
import kr.co.ticketon.member.entity.Role;

/**
 * 로그인 기록 · 토큰 교체 규칙 (DB 없이 저장소만 흉내 낸다)
 * - 일반 회원은 새 로그인 때 다른 기기 로그아웃, 관리자는 동시 접속 허용
 * - access 토큰이 넉넉하면 refresh 를 교체하지 않음 (새로고침 연타 대비)
 * - 교체 직후 직전 토큰은 잠깐 받아 주고, 그보다 오래된 토큰은 거절
 */
@ExtendWith(MockitoExtension.class)
class TokenServiceTest {

    private static final String SECRET = Base64.getEncoder()
            .encodeToString("ticketon-test-secret-key-0123456789abcdef".getBytes(StandardCharsets.UTF_8));

    @Mock RefreshTokenRepository refreshTokenRepository;

    private TokenService service;
    private Member member;
    private RefreshToken record;

    @BeforeEach
    void setUp() {
        JwtTokenProvider jwt = new JwtTokenProvider(SECRET, Duration.ofMinutes(30), Duration.ofDays(14));
        service = new TokenService(jwt, refreshTokenRepository);
        ReflectionTestUtils.setField(service, "cookieSecure", false);
        ReflectionTestUtils.setField(service, "cookieSameSite", "Lax");

        member = Member.create("fan1", "fan1@test.com", "{noop}x", "팬1", null);
        ReflectionTestUtils.setField(member, "id", 7L);
        record = new RefreshToken(member, LocalDateTime.now().plusDays(14));
        ReflectionTestUtils.setField(record, "id", 70L);
    }

    @Test
    void userLoginLogsOutOtherDevices() {
        login();
        verify(refreshTokenRepository).deleteAllByMemberId(7L);
    }

    @Test
    void adminLoginKeepsOtherDevices() {
        member.changeByAdmin("관리자", Role.ADMIN, MemberStatus.ACTIVE);
        login();
        verify(refreshTokenRepository, never()).deleteAllByMemberId(anyLong());
    }

    @Test
    void refreshWithFreshAccessTokenKeepsCookies() {
        MockHttpServletResponse first = login();
        String refresh = cookie(first, TokenService.REFRESH_TOKEN_COOKIE);
        String access = cookie(first, TokenService.ACCESS_TOKEN_COOKIE);
        when(refreshTokenRepository.lock(70L)).thenReturn(Optional.of(record));

        MockHttpServletResponse second = new MockHttpServletResponse();
        service.refresh(refresh, access, second);

        assertTrue(second.getHeaders("Set-Cookie").isEmpty(), "토큰을 바꾸지 않았으니 쿠키도 내려주지 않는다");
        assertTrue(record.matches(HashUtil.sha256Hex(refresh)));
    }

    @Test
    void refreshWithoutAccessTokenRotates() {
        String refresh = cookie(login(), TokenService.REFRESH_TOKEN_COOKIE);
        when(refreshTokenRepository.lock(70L)).thenReturn(Optional.of(record));

        MockHttpServletResponse second = new MockHttpServletResponse();
        service.refresh(refresh, null, second);

        String rotated = cookie(second, TokenService.REFRESH_TOKEN_COOKIE);
        assertNotEquals(refresh, rotated);
        assertTrue(record.matches(HashUtil.sha256Hex(rotated)));
    }

    @Test
    void justRotatedTokenIsAcceptedOnce() {
        String original = cookie(login(), TokenService.REFRESH_TOKEN_COOKIE);
        when(refreshTokenRepository.lock(70L)).thenReturn(Optional.of(record));
        service.refresh(original, null, new MockHttpServletResponse());

        // 응답을 못 받고 새로고침 → 브라우저에는 아직 original 이 남아 있다
        MockHttpServletResponse retry = new MockHttpServletResponse();
        service.refresh(original, null, retry);

        assertTrue(record.matches(HashUtil.sha256Hex(cookie(retry, TokenService.REFRESH_TOKEN_COOKIE))));
    }

    @Test
    void olderTokenIsRejected() {
        String first = cookie(login(), TokenService.REFRESH_TOKEN_COOKIE);
        when(refreshTokenRepository.lock(70L)).thenReturn(Optional.of(record));
        MockHttpServletResponse r2 = new MockHttpServletResponse();
        service.refresh(first, null, r2);
        String second = cookie(r2, TokenService.REFRESH_TOKEN_COOKIE);
        service.refresh(second, null, new MockHttpServletResponse());   // 이제 직전 토큰은 second

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.refresh(first, null, new MockHttpServletResponse()));
        assertEquals(ErrorCode.REFRESH_TOKEN_INVALID, e.getErrorCode());
    }

    private MockHttpServletResponse login() {
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenReturn(record);
        MockHttpServletResponse response = new MockHttpServletResponse();
        service.login(member, response);
        return response;
    }

    /** Set-Cookie 헤더에서 쿠키 값 꺼내기 */
    private static String cookie(MockHttpServletResponse response, String name) {
        return response.getHeaders("Set-Cookie").stream()
                .filter(header -> header.startsWith(name + "="))
                .map(header -> header.substring(name.length() + 1, header.indexOf(';')))
                .findFirst()
                .orElseThrow(() -> new AssertionError(name + " 쿠키가 없음"));
    }
}
