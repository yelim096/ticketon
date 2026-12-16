package kr.co.ticketon.global.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import kr.co.ticketon.auth.token.TokenService;
import kr.co.ticketon.member.entity.Role;

/**
 * 실제 SecurityConfig 필터 체인으로 "CSRF 토큰 발급 → 로그인 상태 GET → 변경 요청(POST)" 흐름을 검증한다.
 *
 * 재발 방지 대상 (SecurityConfig 의 sessionAuthenticationStrategy 주석):
 * 기본 CsrfAuthenticationStrategy 는 인증된 요청마다 XSRF-TOKEN 쿠키를 지운다(Max-Age=0).
 * JWT 는 요청마다 인증을 다시 넣으므로 로그인 후 GET 응답에도 쿠키 삭제가 붙어, 바로 다음 POST 가 403(CSRF_TOKEN_INVALID)이 됐다.
 *
 * DB·.env 없이 돌도록 Spring Boot 전체가 아니라 SecurityConfig 와 시험용 컨트롤러만 올린다.
 * TokenService 는 가짜(mock)로 두고, 브라우저처럼 응답의 Set-Cookie 를 다음 요청에 반영한다.
 */
@SpringJUnitWebConfig(classes = {SecurityConfig.class, SecurityFlowIntegrationTest.TestConfig.class})
// 가짜 TokenService 에도 @Value 필드 주입이 일어나므로 값을 채워 둔다
@TestPropertySource(properties = {"app.cookie.secure=false", "app.cookie.same-site=Lax"})
class SecurityFlowIntegrationTest {

    private static final String VALID_ACCESS_TOKEN = "valid-access-token";
    private static final String XSRF_COOKIE = "XSRF-TOKEN";
    private static final String XSRF_HEADER = "X-XSRF-TOKEN";

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;
    /** 브라우저 쿠키 저장소 흉내: 이름 → 값 */
    private final Map<String, String> browserCookies = new LinkedHashMap<>();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        browserCookies.put(TokenService.ACCESS_TOKEN_COOKIE, VALID_ACCESS_TOKEN);
    }

    @Test
    @DisplayName("로그인 상태 GET 응답이 XSRF-TOKEN 쿠키를 지우지 않는다")
    void authenticatedGet_keepsCsrfCookie() throws Exception {
        issueCsrfToken();

        MvcResult result = send(get("/api/test/me"));

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        Cookie cleared = result.getResponse().getCookie(XSRF_COOKIE);
        assertThat(cleared == null || cleared.getMaxAge() != 0)
                .as("인증된 GET 응답에 'XSRF-TOKEN=; Max-Age=0' 이 붙으면 다음 변경 요청이 403 이 된다")
                .isTrue();
    }

    @Test
    @DisplayName("CSRF 발급 → 로그인 상태 GET → POST 흐름이 403 없이 성공한다")
    void csrfThenGetThenPost_succeeds() throws Exception {
        issueCsrfToken();
        send(get("/api/test/me"));

        String token = browserCookies.get(XSRF_COOKIE);
        assertThat(token).as("GET 뒤에도 브라우저에 XSRF-TOKEN 쿠키가 남아 있어야 한다").isNotBlank();

        MvcResult result = send(post("/api/test/action").header(XSRF_HEADER, token));

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("CSRF 헤더 없는 POST 는 403 (CSRF 검사가 실제로 켜져 있는지 확인)")
    void postWithoutCsrfHeader_isForbidden() throws Exception {
        issueCsrfToken();

        MvcResult result = send(post("/api/test/action"));

        assertThat(result.getResponse().getStatus()).isEqualTo(403);
    }

    @Test
    @DisplayName("로그인 없이 보호된 API → 401")
    void unauthenticated_isUnauthorized() throws Exception {
        browserCookies.remove(TokenService.ACCESS_TOKEN_COOKIE);

        MvcResult result = send(get("/api/test/me"));

        assertThat(result.getResponse().getStatus()).isEqualTo(401);
    }

    // ----- 도우미 -----

    /** 앱 시작 시 프런트가 부르는 GET /api/auth/csrf */
    private void issueCsrfToken() throws Exception {
        send(get("/api/auth/csrf"));
        assertThat(browserCookies.get(XSRF_COOKIE)).as("XSRF-TOKEN 쿠키가 발급돼야 한다").isNotBlank();
    }

    /** 브라우저 쿠키를 실어 보내고, 응답의 Set-Cookie 를 브라우저 저장소에 반영한다 (Max-Age=0 이면 삭제) */
    private MvcResult send(MockHttpServletRequestBuilder request) throws Exception {
        if (!browserCookies.isEmpty()) {
            request.cookie(browserCookies.entrySet().stream()
                    .map(entry -> new Cookie(entry.getKey(), entry.getValue()))
                    .toArray(Cookie[]::new));
        }
        MvcResult result = mockMvc.perform(request).andReturn();
        for (Cookie cookie : result.getResponse().getCookies()) {
            if (cookie.getMaxAge() == 0 || cookie.getValue() == null || cookie.getValue().isEmpty()) {
                browserCookies.remove(cookie.getName());
            } else {
                browserCookies.put(cookie.getName(), cookie.getValue());
            }
        }
        return result;
    }

    @Configuration
    @EnableWebMvc
    static class TestConfig {

        @Bean
        TokenService tokenService() {
            TokenService tokenService = mock(TokenService.class);
            when(tokenService.authenticate(eq(VALID_ACCESS_TOKEN))).thenReturn(new MemberPrincipal(1L, Role.USER));
            return tokenService;
        }

        /** 응답 본문(메시지 JSON)은 이 테스트 대상이 아니므로 상태 코드만 쓴다 */
        @Bean
        SecurityExceptionHandler securityExceptionHandler() throws Exception {
            SecurityExceptionHandler handler = mock(SecurityExceptionHandler.class);
            doAnswer(invocation -> {
                invocation.<HttpServletResponse>getArgument(1).setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                return null;
            }).when(handler).commence(any(), any(), any(AuthenticationException.class));
            doAnswer(invocation -> {
                invocation.<HttpServletResponse>getArgument(1).setStatus(HttpServletResponse.SC_FORBIDDEN);
                return null;
            }).when(handler).handle(any(), any(), any());
            return handler;
        }

        @Bean
        FlowController flowController() {
            return new FlowController();
        }
    }

    @RestController
    static class FlowController {

        /** AuthController.csrf 와 같은 방식으로 토큰을 꺼내 쿠키 발급을 일으킨다 */
        @GetMapping("/api/auth/csrf")
        String csrf(CsrfToken token) {
            return token.getToken();
        }

        /** 로그인이 필요한 조회 (예: 배지·대시보드) */
        @GetMapping("/api/test/me")
        String me() {
            return "ok";
        }

        /** 로그인이 필요한 변경 요청 */
        @PostMapping("/api/test/action")
        String action() {
            return "ok";
        }
    }
}
