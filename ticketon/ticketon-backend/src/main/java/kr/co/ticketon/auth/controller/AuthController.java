package kr.co.ticketon.auth.controller;

import java.util.Map;

import org.springframework.http.HttpStatus;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import kr.co.ticketon.auth.captcha.CaptchaService;
import kr.co.ticketon.auth.service.AuthService;
import kr.co.ticketon.auth.token.TokenService;
import kr.co.ticketon.global.response.ApiResponse;
import kr.co.ticketon.global.util.ValidationPatterns;
import kr.co.ticketon.member.dto.MemberDto;
import lombok.RequiredArgsConstructor;

/**
 * 회원가입 · 로그인 · 로그아웃 · 토큰 재발급 · 비밀번호 재설정 · 보안문자 · CSRF API (로그인 불필요)
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final TokenService tokenService;
    private final CaptchaService captchaService;

    /**
     * CSRF 토큰 발급. 앱 시작 시 한 번 호출하면 XSRF-TOKEN 쿠키가 생기고,
     * 이후 변경 요청(POST·PUT·PATCH·DELETE)에 axios 가 X-XSRF-TOKEN 헤더로 자동 전송한다.
     */
    @GetMapping("/csrf")
    public ApiResponse<Map<String, String>> csrf(
            CsrfToken token, HttpServletRequest request, HttpServletResponse response) {
        // 기존에 /api/auth 경로에만 발급된 쿠키가 남아 있어도 모든 API 경로에서 쓸 수 있게
        // 동일한 토큰을 사이트 루트 경로에 다시 설정한다.
        Cookie csrfCookie = new Cookie("XSRF-TOKEN", token.getToken());
        csrfCookie.setPath("/");
        csrfCookie.setHttpOnly(false);
        csrfCookie.setSecure(request.isSecure());
        response.addCookie(csrfCookie);
        // 이전 기본 경로로 저장된 동명 쿠키가 더 구체적인 경로에서 먼저 전송되면
        // Spring이 브라우저의 루트 쿠키와 다른 값을 읽을 수 있으므로 구형 쿠키를 제거한다.
        for (String legacyPath : new String[] { "/api", "/api/auth" }) {
            Cookie legacyCookie = new Cookie("XSRF-TOKEN", "");
            legacyCookie.setPath(legacyPath);
            legacyCookie.setMaxAge(0);
            legacyCookie.setHttpOnly(false);
            legacyCookie.setSecure(request.isSecure());
            response.addCookie(legacyCookie);
        }
        return ApiResponse.ok(Map.of("token", token.getToken()));
    }

    /** 회원가입. 요청: { id, password, name, email 또는 phone (인증을 마친 쪽) } */
    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<MemberDto> signup(@Validated(MemberDto.Signup.class) @RequestBody MemberDto request) {
        return ApiResponse.ok(authService.signup(request));
    }

    /** 아이디 중복 확인. 예) GET /api/auth/id/availability?id=hong123 → { available: true } */
    @GetMapping("/id/availability")
    public ApiResponse<Map<String, Boolean>> checkId(
            @RequestParam @NotBlank(message = "{validation.id.required}")
            @Pattern(regexp = ValidationPatterns.LOGIN_ID, message = "{validation.id.pattern}") String id) {
        return ApiResponse.ok(Map.of("available", authService.isIdAvailable(id)));
    }

    /**
     * 로그인 (일반 회원·관리자 모두 가능, 화면은 응답의 role 로 이동할 곳을 정한다). 요청: { id, password }.
     * 토큰은 HttpOnly 쿠키로, 회원 정보는 본문으로.
     * 보안문자가 필요한 상태면 X-Captcha-Id, X-Captcha-Answer 헤더를 함께 보낸다.
     */
    @PostMapping("/login")
    public ApiResponse<MemberDto> login(@Validated(MemberDto.Login.class) @RequestBody MemberDto request,
                                        @RequestHeader(value = "X-Captcha-Id", required = false) String captchaId,
                                        @RequestHeader(value = "X-Captcha-Answer", required = false) String captchaAnswer,
                                        HttpServletResponse response) {
        return ApiResponse.ok(authService.login(request, captchaId, captchaAnswer, response));
    }

    /**
     * access 토큰 재발급 (refresh_token 쿠키 사용). 응답 data: { refreshed: true | false }
     * - 쿠키가 아예 없으면(로그인 전) 오류 대신 200 + refreshed=false → 브라우저 콘솔에 401 이 찍히지 않는다
     * - 쿠키가 있는데 만료·위조·강제 로그아웃이면 401 REFRESH_TOKEN_INVALID + 쿠키 삭제
     * - access 토큰이 5분 넘게 남았으면 토큰을 바꾸지 않고 refreshed=true (쿠키 그대로)
     */
    @PostMapping("/refresh")
    public ApiResponse<Map<String, Boolean>> refresh(
            @CookieValue(value = TokenService.REFRESH_TOKEN_COOKIE, required = false) String refreshToken,
            @CookieValue(value = TokenService.ACCESS_TOKEN_COOKIE, required = false) String accessToken,
            HttpServletResponse response) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return ApiResponse.ok(Map.of("refreshed", false));
        }
        // access 토큰이 넉넉히 남았으면 교체 없이 통과 (새로고침 연타로 로그아웃되는 문제 방지 — TokenService 주석 참고)
        tokenService.refresh(refreshToken, accessToken, response);
        return ApiResponse.ok(Map.of("refreshed", true));
    }

    /** 로그아웃: 이 브라우저의 로그인 기록을 지우고 쿠키 삭제 */
    @PostMapping("/logout")
    public ApiResponse<Void> logout(
            @CookieValue(value = TokenService.REFRESH_TOKEN_COOKIE, required = false) String refreshToken,
            HttpServletResponse response) {
        tokenService.logout(refreshToken, response);
        return ApiResponse.ok();
    }

    /** 비밀번호 찾기 (이메일 또는 문자 인증 후). 요청: { id, password(새 비밀번호), email 또는 phone } */
    @PostMapping("/password/reset")
    public ApiResponse<Void> resetPassword(@Validated(MemberDto.PasswordReset.class) @RequestBody MemberDto request) {
        authService.resetPassword(request);
        return ApiResponse.ok();
    }

    /** 보안문자 발급 → { captchaId, image, expiresInSeconds }. 로그인 실패 응답에 captchaRequired=true 가 오면 호출 */
    @GetMapping("/captcha")
    public ApiResponse<Map<String, Object>> captcha() {
        return ApiResponse.ok(captchaService.issue());
    }
}
