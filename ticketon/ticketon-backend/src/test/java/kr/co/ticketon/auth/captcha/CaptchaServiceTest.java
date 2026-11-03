package kr.co.ticketon.auth.captcha;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** 보안문자: 대소문자 무시, 한 번 검증하면 폐기 */
class CaptchaServiceTest {

    private final CaptchaService service = new CaptchaService();

    @Test
    @SuppressWarnings("unchecked")
    void verifiesOnceIgnoringCase() {
        String captchaId = (String) service.issue().get("captchaId");
        Map<String, String> answers = (Map<String, String>) ReflectionTestUtils.getField(service, "answers");
        String answer = answers.get(captchaId);

        assertTrue(service.verify(captchaId, " " + answer.toLowerCase(Locale.ROOT) + " "));
        assertFalse(service.verify(captchaId, answer), "한 번 쓴 보안문자는 다시 쓸 수 없다");
    }

    @Test
    void wrongAnswerAlsoDiscardsCaptcha() {
        String captchaId = (String) service.issue().get("captchaId");
        assertFalse(service.verify(captchaId, "WRONG"));
        assertFalse(service.verify(captchaId, "WRONG"));
        assertFalse(service.verify(null, "ABCDE"));
    }
}
