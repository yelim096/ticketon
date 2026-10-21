package kr.co.ticketon.global.security;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kr.co.ticketon.auth.token.TokenService;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.util.CookieUtil;
import lombok.RequiredArgsConstructor;

/**
 * 요청마다 액세스 토큰을 확인해 SecurityContext 에 회원 정보를 넣는다.
 * 토큰 서명만 보지 않고 DB 의 로그인 기록(refresh_token 행)과 회원 상태까지 확인한다. (TokenService.authenticate)
 * 토큰 위치: access_token 쿠키 (기본) → 없으면 Authorization: Bearer 헤더 (Postman 테스트용)
 *
 * 토큰이 없거나 잘못돼도 여기서 바로 막지 않는다. 인증이 필요한 URL 이면
 * SecurityExceptionHandler 가 401 응답을 만들고, 이때 만료/위조 구분을 위해 요청 속성에 오류 코드를 남긴다.
 *
 * 주의: @Component 로 등록하면 서블릿 필터로도 한 번 더 등록되므로 SecurityConfig 에서 직접 생성한다.
 */
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    public static final String AUTH_ERROR_ATTRIBUTE = JwtAuthenticationFilter.class.getName() + ".AUTH_ERROR";
    private static final String BEARER_PREFIX = "Bearer ";

    private final TokenService tokenService;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        resolveToken(request).ifPresent(token -> authenticate(request, token));
        filterChain.doFilter(request, response);
    }

    private void authenticate(HttpServletRequest request, String token) {
        try {
            MemberPrincipal principal = tokenService.authenticate(token); // 서명·만료 + DB 로그인 기록·회원 상태 확인
            UsernamePasswordAuthenticationToken authentication = UsernamePasswordAuthenticationToken.authenticated(
                    principal, null, List.of(new SimpleGrantedAuthority(principal.getAuthority())));

            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
        } catch (BusinessException e) {
            request.setAttribute(AUTH_ERROR_ATTRIBUTE, e.getErrorCode());
        }
    }

    private Optional<String> resolveToken(HttpServletRequest request) {
        Optional<String> cookieToken = CookieUtil.getValue(request, TokenService.ACCESS_TOKEN_COOKIE);
        if (cookieToken.isPresent()) {
            return cookieToken;
        }
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            return Optional.of(header.substring(BEARER_PREFIX.length()).trim()).filter(value -> !value.isEmpty());
        }
        return Optional.empty();
    }
}
