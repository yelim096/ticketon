package kr.co.ticketon.global.util;

import java.util.regex.Pattern;

import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 요청을 보낸 클라이언트 IP. (IP 별 요청 제한 · 감사 로그)
 *
 * nginx 같은 프록시 뒤에서 실행하면 request.getRemoteAddr() 는 항상 프록시 주소(127.0.0.1)라서
 * 프록시가 붙여 주는 X-Real-IP / X-Forwarded-For 를 봐야 한다.
 * 단, 이 헤더는 누구나 직접 넣을 수 있으므로 "프록시 뒤에서 실행할 때만"(trustProxy) 믿는다.
 */
public final class ClientIpUtil {

    /** RateLimitFilter 가 요청마다 판단한 IP 를 넣어 두는 요청 속성 이름 */
    public static final String ATTRIBUTE = ClientIpUtil.class.getName() + ".IP";

    /** IPv4 · IPv6 글자만 (로그에 이상한 값이 들어가지 않게) */
    private static final Pattern SAFE_IP = Pattern.compile("[0-9A-Fa-f:.]{2,45}");

    private ClientIpUtil() {
    }

    public static String resolve(HttpServletRequest request, boolean trustProxy) {
        if (trustProxy) {
            String realIp = clean(request.getHeader("X-Real-IP"));
            if (realIp != null) {
                return realIp;
            }
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null) {
                // "클라이언트, 프록시1, 프록시2" → 맨 앞이 실제 클라이언트
                String first = clean(forwarded.split(",")[0]);
                if (first != null) {
                    return first;
                }
            }
        }
        String remote = clean(request.getRemoteAddr());
        return remote != null ? remote : "unknown";
    }

    /** 지금 처리 중인 요청의 IP. 요청 밖(예약 작업 등)이면 "-" */
    public static String current() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (!(attributes instanceof ServletRequestAttributes servlet)) {
            return "-";
        }
        HttpServletRequest request = servlet.getRequest();
        Object resolved = request.getAttribute(ATTRIBUTE);
        return resolved instanceof String ip ? ip : resolve(request, false);
    }

    private static String clean(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return SAFE_IP.matcher(trimmed).matches() ? trimmed : null;
    }
}
