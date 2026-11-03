package kr.co.ticketon.global.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.time.Duration;
import java.util.Locale;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.i18n.FixedLocaleResolver;

import kr.co.ticketon.global.exception.ErrorMessageResolver;
import kr.co.ticketon.global.util.ClientIpUtil;
import tools.jackson.databind.json.JsonMapper;

/** IP 별 요청 제한: 규칙 · 한도 초과 429 · 시간 창 · 프록시 IP */
class RateLimitFilterTest {

    private RateLimitFilter filter(boolean trustProxy) {
        return new RateLimitFilter(JsonMapper.builder().build(), mock(ErrorMessageResolver.class),
                new FixedLocaleResolver(Locale.KOREAN), true, trustProxy, 2, 30, 10, 20);
    }

    @Test
    void picksRuleByPath() {
        RateLimitFilter filter = filter(false);
        assertEquals("login", filter.ruleFor("POST", "/api/auth/login").name());
        assertEquals("login", filter.ruleFor("POST", "/api/members/me/password/verify").name(), "비밀번호 재확인도 대입 방지");
        assertEquals("verification", filter.ruleFor("POST", "/api/auth/verifications/signup").name());
        assertNull(filter.ruleFor("POST", "/api/auth/verifications/confirm"), "인증번호 확인은 대상별 실패 횟수로 막는다");
        assertEquals("account", filter.ruleFor("POST", "/api/auth/signup").name());
        assertEquals("captcha", filter.ruleFor("GET", "/api/seats/captcha").name());
        assertNull(filter.ruleFor("GET", "/api/performances"));
    }

    @Test
    void blocksAfterLimitWith429() throws Exception {
        RateLimitFilter filter = filter(false);
        assertEquals(200, call(filter, "1.1.1.1").getStatus());
        assertEquals(200, call(filter, "1.1.1.1").getStatus());

        MockHttpServletResponse blocked = call(filter, "1.1.1.1");
        assertEquals(429, blocked.getStatus());
        assertNotNull(blocked.getHeader("Retry-After"));
        assertTrue(blocked.getContentAsString().contains("TOO_MANY_REQUESTS"));

        assertEquals(200, call(filter, "2.2.2.2").getStatus(), "다른 IP 는 따로 센다");
    }

    @Test
    void windowResets() {
        RateLimitFilter filter = filter(false);
        long now = 1_000_000L;
        assertEquals(0, filter.tryAcquire("login:x", 1, Duration.ofMinutes(1), now));
        assertTrue(filter.tryAcquire("login:x", 1, Duration.ofMinutes(1), now + 1_000) > 0);
        assertEquals(0, filter.tryAcquire("login:x", 1, Duration.ofMinutes(1), now + 61_000));
    }

    @Test
    void proxyHeaderOnlyTrustedWhenConfigured() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Real-IP", "9.9.9.9");

        filter(false).doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
        assertEquals("127.0.0.1", request.getAttribute(ClientIpUtil.ATTRIBUTE));

        MockHttpServletRequest proxied = new MockHttpServletRequest("POST", "/api/auth/login");
        proxied.setRemoteAddr("127.0.0.1");
        proxied.addHeader("X-Real-IP", "9.9.9.9");
        filter(true).doFilter(proxied, new MockHttpServletResponse(), new MockFilterChain());
        assertEquals("9.9.9.9", proxied.getAttribute(ClientIpUtil.ATTRIBUTE));
    }

    private MockHttpServletResponse call(RateLimitFilter filter, String ip) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
        request.setRemoteAddr(ip);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }
}
