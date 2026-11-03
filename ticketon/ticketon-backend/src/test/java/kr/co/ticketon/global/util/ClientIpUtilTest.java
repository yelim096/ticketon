package kr.co.ticketon.global.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

/** 클라이언트 IP: 프록시 헤더는 믿을 때만, 이상한 값은 버림 */
class ClientIpUtilTest {

    @Test
    void usesForwardedHeadersOnlyWhenTrusted() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Forwarded-For", "203.0.113.5, 10.0.0.1");

        assertEquals("127.0.0.1", ClientIpUtil.resolve(request, false));
        assertEquals("203.0.113.5", ClientIpUtil.resolve(request, true));
    }

    @Test
    void ignoresInjectedValues() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Real-IP", "1.2.3.4\nFAKE LOG LINE");

        assertEquals("127.0.0.1", ClientIpUtil.resolve(request, true));
    }

    @Test
    void outsideRequestIsDash() {
        assertEquals("-", ClientIpUtil.current());
    }
}
