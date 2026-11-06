package kr.co.ticketon.global.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.session.NullAuthenticatedSessionStrategy;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

import kr.co.ticketon.auth.token.TokenService;
import lombok.RequiredArgsConstructor;

/**
 * Spring Security 7 설정 (JWT + HttpOnly 쿠키, 세션 사용 안 함).
 *
 * 다른 팀원 API 경로 규칙은 아래 authorizeHttpRequests 에 추가한다.
 * 세밀한 권한은 컨트롤러 메서드에 @PreAuthorize("hasRole('ADMIN')") 처럼 써도 된다.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    /** 로그인 없이 조회 가능한 GET API (공연 목록·상세 등). 팀원 경로에 맞게 수정 */
    private static final String[] PUBLIC_GET_PATTERNS = {
            "/api/performances",
            "/api/performances/**",
            "/api/performances/ranking",
            "/api/venues/**",
            "/api/notices/**",
            "/api/faqs/**",
            "/api/events",
            "/api/events/**"
    };

    private final TokenService tokenService;
    private final SecurityExceptionHandler securityExceptionHandler;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // CORS 설정(WebConfig.addCorsMappings)을 확인하고 그 규칙에 따라 요청을 처리
                .cors(Customizer.withDefaults())
                /*
                 * CSRF(Cross-Site Request Forgery, 사이트 간 요청 위조) 방어.
                 * 쿠키 인증을 쓰므로 변경 요청(POST·PUT·PATCH·DELETE)은 CSRF 토큰 헤더를 검사한다.
                 *
                 * CookieCsrfTokenRepository.withHttpOnlyFalse():
                 *   CSRF 토큰을 브라우저 쿠키(XSRF-TOKEN)에 저장. 자바스크립트가 읽을 수 있어야 하므로 HttpOnly 를 끈다.
                 *   (JWT 쿠키는 HttpOnly 그대로)
                 * CsrfTokenRequestAttributeHandler:
                 *   요청 헤더(X-XSRF-TOKEN) 값이 쿠키 값과 같은지 그대로 비교한다.
                 *
                 * 흐름: 앱 시작 시 GET /api/auth/csrf → XSRF-TOKEN 쿠키 발급
                 *       → axios 가 변경 요청마다 쿠키 값을 X-XSRF-TOKEN 헤더로 자동 전송 → 서버가 일치 확인
                 * 지금은 외부 서버가 호출하는 API 가 없다. 결제 웹훅 등을 붙이면 그 주소만
                 * .ignoringRequestMatchers("/api/payments/webhook") 처럼 CSRF 검사에서 빼야 한다 (외부 서버는 CSRF 토큰이 없음).
                 */
                .csrf(csrf -> csrf
                        .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                        .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler())
                        // 기본 CsrfAuthenticationStrategy 를 끈다.
                        // 기본값은 '로그인된 요청'을 볼 때마다 XSRF-TOKEN 쿠키를 지우고(saveToken(null)) 새로 만들려 한다.
                        // JWT 는 요청마다 인증을 다시 넣기 때문에 badges·dashboard 같은 GET 응답에도
                        // 'XSRF-TOKEN=; Max-Age=0' 이 붙어, 바로 다음 변경 요청이 매번 CSRF_TOKEN_INVALID 로 실패했다.
                        .sessionAuthenticationStrategy(new NullAuthenticatedSessionStrategy()))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exception -> exception
                        // 인증 없이 보호된 URL 호출 → 401
                        .authenticationEntryPoint(securityExceptionHandler)
                        // 인증은 되었지만 권한 없음, 또는 CSRF 토큰 불일치 → 403
                        .accessDeniedHandler(securityExceptionHandler))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/error").permitAll()
                        // 회원가입·로그인·토큰 재발급·인증번호·보안문자·CSRF 토큰
                        .requestMatchers("/api/auth/**").permitAll()
                        // 관리자 (회원 관리 등)
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        // 관리자 (KOPIS 데이터 적재 및 단건 재처리)
                        .requestMatchers(HttpMethod.POST, "/api/kopis/sync").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/kopis/sync/status/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/kopis/sync/detail/*").hasRole("ADMIN")
                        // 서버 상태 확인 (로드밸런서·모니터링용). health 외 Actuator 엔드포인트는 application.yml 에서 노출하지 않는다
                        .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                        // 운영 지표 (요청 수·응답 시간·DB 연결 풀 등) — 관리자만. 예) GET /actuator/metrics/http.server.requests
                        .requestMatchers("/actuator/**").hasRole("ADMIN")
                        // 공개 조회
                        .requestMatchers(HttpMethod.GET, PUBLIC_GET_PATTERNS).permitAll()
                        // 그 밖의 API 는 로그인 필요 (회원정보, 예매, 결제 등)
                        .requestMatchers("/api/**").authenticated()
                        // API 가 아닌 경로 (정적 파일 등)
                        .anyRequest().permitAll())
                // 아이디·비밀번호 필터보다 먼저 JWT 쿠키를 확인해 인증 정보를 넣는다
                .addFilterBefore(new JwtAuthenticationFilter(tokenService), UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
