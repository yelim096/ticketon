package kr.co.ticketon.global.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.LocaleResolver;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.global.exception.ErrorMessageResolver;
import kr.co.ticketon.global.response.ApiResponse;
import kr.co.ticketon.global.util.ClientIpUtil;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

/**
 * IP 별 요청 제한 (서버 메모리, 고정 시간 창 방식).
 *
 * 로그인 대입 · 보안문자 연타 · 인증번호 발송(문자 요금) · 가입 남용처럼 "돈이 들거나 무차별 대입이 되는" 요청만 제한한다.
 * 같은 IP 가 정해진 시간 안에 한도를 넘으면 컨트롤러까지 가지 않고 429 TOO_MANY_REQUESTS + Retry-After 헤더로 답한다.
 *
 *   POST  *   POST /api/auth/login, /api/auth/admin/login, /api/members/me/password/verify : app.rate-limit.login-per-minute (1분, 비밀번호 대입 방지)
 *   GET  /api/auth/captcha, /api/seats/captcha : app.rate-limit.captcha-per-minute (1분)
 *   POST /api/auth/verifications/{목적}   : app.rate-limit.verification-per-hour    (1시간, /confirm 은 제외)
 *   POST /api/auth/signup, /password/reset : app.rate-limit.account-per-hour       (1시간)
 *
 * 요청마다 판단한 클라이언트 IP 를 요청 속성(ClientIpUtil.ATTRIBUTE)에 남겨 감사 로그에서도 같은 IP 를 쓴다.
 * 서버를 여러 대 띄우면 서버마다 따로 센다 (그때는 nginx limit_req 나 Redis 로 옮긴다).
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)   // RequestIdFilter 바로 다음 (요청 번호가 붙은 뒤), 시큐리티 필터보다 먼저
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Duration MINUTE = Duration.ofMinutes(1);
    private static final Duration HOUR = Duration.ofHours(1);

    private final JsonMapper jsonMapper;
    private final ErrorMessageResolver messageResolver;
    private final LocaleResolver localeResolver;
    private final boolean enabled;
    private final boolean trustProxy;
    private final int loginPerMinute;
    private final int captchaPerMinute;
    private final int verificationPerHour;
    private final int accountPerHour;

    /** "규칙:IP" → 현재 시간 창 */
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    public RateLimitFilter(
            JsonMapper jsonMapper,
            ErrorMessageResolver messageResolver,
            LocaleResolver localeResolver,
            @Value("${app.rate-limit.enabled:true}") boolean enabled,
            @Value("${app.rate-limit.trust-proxy:false}") boolean trustProxy,
            @Value("${app.rate-limit.login-per-minute:10}") int loginPerMinute,
            @Value("${app.rate-limit.captcha-per-minute:30}") int captchaPerMinute,
            @Value("${app.rate-limit.verification-per-hour:10}") int verificationPerHour,
            @Value("${app.rate-limit.account-per-hour:20}") int accountPerHour) {
        this.jsonMapper = jsonMapper;
        this.messageResolver = messageResolver;
        this.localeResolver = localeResolver;
        this.enabled = enabled;
        this.trustProxy = trustProxy;
        this.loginPerMinute = loginPerMinute;
        this.captchaPerMinute = captchaPerMinute;
        this.verificationPerHour = verificationPerHour;
        this.accountPerHour = accountPerHour;
    }

    /** 한 IP · 한 규칙의 시간 창 (시작 시각, 그 안의 요청 수) */
    private static final class Window {
        private final long startMillis;
        private int count;

        private Window(long startMillis) {
            this.startMillis = startMillis;
        }
    }

    /** 규칙 하나 (이름, 한도, 시간 창) */
    record Rule(String name, int limit, Duration window) {
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String ip = ClientIpUtil.resolve(request, trustProxy);
        request.setAttribute(ClientIpUtil.ATTRIBUTE, ip);

        Rule rule = enabled ? ruleFor(request.getMethod(), request.getRequestURI()) : null;
        if (rule != null && rule.limit() > 0) {
            long retryAfter = tryAcquire(rule.name() + ":" + ip, rule.limit(), rule.window(), System.currentTimeMillis());
            if (retryAfter > 0) {
                log.warn("[AUDIT] 요청 제한 초과: rule={}, ip={}, path={}", rule.name(), ip, request.getRequestURI());
                reject(request, response, retryAfter);
                return;
            }
        }
        filterChain.doFilter(request, response);
    }

    /** 요청에 맞는 규칙. 제한 대상이 아니면 null */
    Rule ruleFor(String method, String uri) {
        if (uri == null) {
            return null;
        }
        if ("POST".equals(method)) {
            if (uri.equals("/api/auth/login") || uri.equals("/api/auth/admin/login")
                    || uri.equals("/api/members/me/password/verify")) {
                return new Rule("login", loginPerMinute, MINUTE);
            }
            if (uri.startsWith("/api/auth/verifications/") && !uri.equals("/api/auth/verifications/confirm")) {
                return new Rule("verification", verificationPerHour, HOUR);
            }
            if (uri.equals("/api/auth/signup") || uri.equals("/api/auth/password/reset")) {
                return new Rule("account", accountPerHour, HOUR);
            }
        }
        if ("GET".equals(method) && (uri.equals("/api/auth/captcha") || uri.equals("/api/seats/captcha"))) {
            return new Rule("captcha", captchaPerMinute, MINUTE);
        }
        return null;
    }

    /**
     * 요청 하나를 센다.
     *
     * @return 0 = 통과, 그 밖 = 한도 초과 (다시 시도까지 남은 초)
     */
    long tryAcquire(String key, int limit, Duration window, long nowMillis) {
        long windowMillis = window.toMillis();
        Window current = windows.compute(key, (k, existing) ->
                existing == null || nowMillis - existing.startMillis >= windowMillis ? new Window(nowMillis) : existing);
        synchronized (current) {
            if (current.count >= limit) {
                long leftMillis = current.startMillis + windowMillis - nowMillis;
                return Math.max(1, (leftMillis + 999) / 1000);
            }
            current.count++;
            return 0;
        }
    }

    /** 끝난 시간 창 정리 (메모리가 계속 늘지 않게) */
    @Scheduled(fixedDelay = 300_000)
    public void removeExpired() {
        long now = System.currentTimeMillis();
        windows.values().removeIf(w -> now - w.startMillis >= HOUR.toMillis());
    }

    private void reject(HttpServletRequest request, HttpServletResponse response, long retryAfterSeconds)
            throws IOException {
        ErrorCode errorCode = ErrorCode.TOO_MANY_REQUESTS;
        // 필터 단계라 컨트롤러와 같은 LocaleResolver 로 언어를 정한다 (SecurityExceptionHandler 와 같음)
        String message = messageResolver.resolve(localeResolver.resolveLocale(request), errorCode, retryAfterSeconds);
        ApiResponse<Map<String, Long>> body = ApiResponse.error(
                errorCode.name(), message, Map.of("retryAfterSeconds", retryAfterSeconds));

        response.setStatus(errorCode.getStatus().value());
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterSeconds));
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(jsonMapper.writeValueAsString(body));
    }
}
