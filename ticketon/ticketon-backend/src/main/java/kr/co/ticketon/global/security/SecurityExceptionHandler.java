package kr.co.ticketon.global.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.LocaleResolver;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.global.exception.ErrorMessageResolver;
import kr.co.ticketon.global.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import tools.jackson.databind.json.JsonMapper;

/**
 * 시큐리티 필터 단계(컨트롤러 밖)의 인증·인가 실패를 공통 응답 JSON 으로 만든다.
 *
 * 401 (commence): 로그인이 필요한 API 를 인증 없이 호출
 *   - 토큰 만료 TOKEN_EXPIRED / 위조·형식 오류 INVALID_TOKEN / 토큰 없음 UNAUTHORIZED
 * 403 (handle): 로그인은 했지만 권한 없음 (예: 일반 회원이 /api/admin/** 호출) → ACCESS_DENIED
 *               변경 요청에 CSRF 토큰 헤더가 없거나 틀림 → CSRF_TOKEN_INVALID
 *
 * 언어는 컨트롤러와 같은 LocaleResolver(WebConfig)로 정한다.
 * Spring Boot 4 는 Jackson 3 (tools.jackson) 의 JsonMapper 를 빈으로 등록한다.
 */
@Component
@RequiredArgsConstructor
public class SecurityExceptionHandler implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final JsonMapper jsonMapper;
    private final ErrorMessageResolver messageResolver;
    private final LocaleResolver localeResolver;

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        Object attribute = request.getAttribute(JwtAuthenticationFilter.AUTH_ERROR_ATTRIBUTE);
        ErrorCode errorCode = attribute instanceof ErrorCode code ? code : ErrorCode.UNAUTHORIZED;
        write(request, response, errorCode);
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        // CSRF 토큰이 없거나 틀린 경우도 AccessDeniedException 으로 들어온다
        ErrorCode errorCode = accessDeniedException instanceof CsrfException
                ? ErrorCode.CSRF_TOKEN_INVALID
                : ErrorCode.ACCESS_DENIED;
        if (accessDeniedException instanceof CsrfException) {
            // 프런트엔드가 /auth/csrf 를 다시 호출할 때 만료된 쿠키 대신 새 토큰을 받도록 한다.
            CookieCsrfTokenRepository.withHttpOnlyFalse().saveToken(null, request, response);
        }
        write(request, response, errorCode);
    }

    private void write(HttpServletRequest request, HttpServletResponse response, ErrorCode errorCode)
            throws IOException {
        String message = messageResolver.resolve(localeResolver.resolveLocale(request), errorCode);
        ApiResponse<Void> body = ApiResponse.error(errorCode.name(), message, null);

        response.setStatus(errorCode.getStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(jsonMapper.writeValueAsString(body));
    }
}
