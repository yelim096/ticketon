package kr.co.ticketon.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** 로그인 실패 횟수 → 보안문자 요구, 성공·시간 경과 시 초기화 */
class LoginAttemptServiceTest {

    private LoginAttemptService service;

    @BeforeEach
    void setUp() {
        service = new LoginAttemptService();
        ReflectionTestUtils.setField(service, "captchaThreshold", 3);
        ReflectionTestUtils.setField(service, "failureReset", Duration.ofMinutes(30));
    }

    @Test
    void requiresCaptchaAfterThreshold() {
        service.recordFailure("fan1");
        service.recordFailure("fan1");
        assertFalse(service.isCaptchaRequired("fan1"));

        assertEquals(3, service.recordFailure("fan1"));
        assertTrue(service.isCaptchaRequired("fan1"));
        assertFalse(service.isCaptchaRequired("fan2"), "다른 아이디는 따로 센다");
    }

    @Test
    void resetClearsFailures() {
        for (int i = 0; i < 3; i++) {
            service.recordFailure("fan1");
        }
        service.reset("fan1");
        assertFalse(service.isCaptchaRequired("fan1"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void oldFailuresExpire() {
        for (int i = 0; i < 3; i++) {
            service.recordFailure("fan1");
        }
        Map<String, Instant> lastFailedAts = (Map<String, Instant>) ReflectionTestUtils.getField(service, "lastFailedAts");
        lastFailedAts.put("fan1", Instant.now().minus(Duration.ofMinutes(31)));

        assertFalse(service.isCaptchaRequired("fan1"));
        assertEquals(1, service.recordFailure("fan1"), "초기화 뒤 1부터 다시 센다");
    }
}
