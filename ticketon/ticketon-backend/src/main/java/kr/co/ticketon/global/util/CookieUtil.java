package kr.co.ticketon.global.util;

import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * HttpOnly 쿠키 읽기·쓰기.
 */
public final class CookieUtil {

    private CookieUtil() {
    }

    public static Optional<String> getValue(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return Optional.empty();
        }
        return Arrays.stream(cookies)
                .filter(cookie -> name.equals(cookie.getName()))
                .map(Cookie::getValue)
                .filter(value -> !value.isBlank())
                .findFirst();
    }

    public static void addHttpOnlyCookie(HttpServletResponse response, String name, String value, String path,
                                         Duration maxAge, boolean secure, String sameSite) {
        ResponseCookie cookie = ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite(sameSite)
                .path(path)
                .maxAge(maxAge)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    /** 같은 이름·경로로 Max-Age=0 쿠키를 내려 브라우저에서 지운다 */
    public static void deleteCookie(HttpServletResponse response, String name, String path,
                                    boolean secure, String sameSite) {
        addHttpOnlyCookie(response, name, "", path, Duration.ZERO, secure, sameSite);
    }
}
