package kr.co.ticketon.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;

/**
 * 솔라피 REST API 로 인증번호 문자 발송 (SDK 없이 직접 호출).
 *
 * 인증 헤더: Authorization: HMAC-SHA256 apiKey=..., date=..., salt=..., signature=...
 *   signature = HMAC-SHA256(date + salt, apiSecret) 의 16진수 문자열
 * 발송: POST https://api.solapi.com/messages/v4/send-many/detail
 *   { "messages": [ { "to": "01012345678", "from": "등록된 발신번호", "text": "..." } ] }
 */
@Slf4j
@Component
public class SmsVerificationSender {

    private static final String SEND_PATH = "/messages/v4/send-many/detail";

    private final RestClient restClient;
    private final String apiKey;
    private final String apiSecret;
    private final String sender;
    private final Duration codeValidity;

    public SmsVerificationSender(@Value("${app.verification.solapi.base-url}") String baseUrl,
                                 @Value("${app.verification.solapi.api-key}") String apiKey,
                                 @Value("${app.verification.solapi.api-secret}") String apiSecret,
                                 @Value("${app.verification.solapi.sender}") String sender,
                                 @Value("${app.verification.code-validity}") Duration codeValidity) {
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
        this.apiKey = apiKey;
        this.apiSecret = apiSecret;
        this.sender = sender;
        this.codeValidity = codeValidity;
    }

    /**
     * @param target 숫자만 남긴 휴대폰 번호
     * @param code   6자리 인증번호 원문
     * @throws BusinessException VERIFICATION_SEND_FAILED
     */
    public void send(String target, String code) {
        String text = "[TicketOn] 인증번호 [%s]를 %d분 안에 입력해 주세요."
                .formatted(code, codeValidity.toMinutes());

        Map<String, Object> body = Map.of("messages", List.of(Map.of(
                "to", target,
                "from", sender,
                "text", text)));

        try {
            Map<String, Object> response = restClient.post()
                    .uri(SEND_PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorizationHeader(apiKey, apiSecret))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(new ParameterizedTypeReference<Map<String, Object>>() {
                    });

            if (response != null && response.get("failedMessageList") instanceof List<?> failed && !failed.isEmpty()) {
                log.error("문자 발송 실패: target={}, failed={}", target, failed);
                throw new BusinessException(ErrorCode.VERIFICATION_SEND_FAILED);
            }
        } catch (RestClientException e) {
            log.error("솔라피 API 호출 실패: target={}", target, e);
            throw new BusinessException(ErrorCode.VERIFICATION_SEND_FAILED);
        }
    }

    static String authorizationHeader(String apiKey, String apiSecret) {
        String date = Instant.now().truncatedTo(ChronoUnit.SECONDS).toString(); // 예) 2026-10-20T05:00:00Z
        String salt = UUID.randomUUID().toString().replace("-", "");
        return "HMAC-SHA256 apiKey=%s, date=%s, salt=%s, signature=%s"
                .formatted(apiKey, date, salt, hmacSha256Hex(apiSecret, date + salt));
    }

    static String hmacSha256Hex(String secret, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 서명 생성 실패", e);
        }
    }
}
