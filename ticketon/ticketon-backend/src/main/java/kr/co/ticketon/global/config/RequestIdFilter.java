package kr.co.ticketon.global.config;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 요청 번호(Request ID) 필터 — 장애·오류를 추적할 때 "이 요청에서 나온 로그"를 한 번에 찾기 위해 쓴다.
 *
 * 1. 요청 헤더 X-Request-Id 가 있으면 그 값을, 없으면 새로 만든 값을 요청 번호로 쓴다.
 *    (역방향 프록시·게이트웨이가 붙여 주는 번호를 그대로 이어 받는다)
 * 2. 로그 MDC 에 requestId 로 넣는다 → application.yml 의 logging.pattern.level 이 로그 줄마다 [요청번호] 로 출력
 * 3. 응답 헤더 X-Request-Id 로도 돌려준다 → 사용자가 오류 화면을 캡처해 오면 개발자 도구의 응답 헤더로 로그를 찾을 수 있다
 *
 * 시큐리티 필터보다 먼저 돌아야 인증 실패 로그에도 번호가 붙으므로 가장 높은 우선순위로 등록한다.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Request-Id";
    public static final String MDC_KEY = "requestId";

    /** 외부에서 받은 값은 영문·숫자·-·_ 64자 이내만 받는다 (로그에 줄바꿈 등을 끼워 넣는 것 방지) */
    private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String requestId = request.getHeader(HEADER);
        if (requestId == null || !SAFE_ID.matcher(requestId).matches()) {
            requestId = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        }

        MDC.put(MDC_KEY, requestId);
        response.setHeader(HEADER, requestId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            // 스레드는 다음 요청에 다시 쓰이므로 반드시 지운다
            MDC.remove(MDC_KEY);
        }
    }
}
