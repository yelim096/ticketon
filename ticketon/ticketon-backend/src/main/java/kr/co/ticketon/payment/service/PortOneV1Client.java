package kr.co.ticketon.payment.service;

import java.math.BigDecimal;
import java.util.Map;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Server-side PortOne V1 REST API client. Credentials are supplied through local configuration. */
@Component
public class PortOneV1Client {

    private static final Logger log = LoggerFactory.getLogger(PortOneV1Client.class);

    private final RestClient restClient;
    private final String apiKey;
    private final String apiSecret;

    public PortOneV1Client(
            @Value("${portone.v1.api-key:}") String apiKey,
            @Value("${portone.v1.api-secret:}") String apiSecret) {
        this.restClient = RestClient.builder().baseUrl("https://api.iamport.kr").build();
        this.apiKey = apiKey;
        this.apiSecret = apiSecret;
    }

    public PaymentSnapshot getPayment(String impUid) {
        // 서버 설정 누락은 사용자 잘못이 아니므로 500(INTERNAL_ERROR)으로 둔다.
        if (apiKey.isBlank() || apiSecret.isBlank()) {
            throw new IllegalStateException("PortOne V1 API 자격 정보가 설정되지 않았습니다.");
        }

        try {
            Map<String, Object> tokenResult = restClient.post()
                    .uri("/users/getToken")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("imp_key", apiKey, "imp_secret", apiSecret))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            String token = stringValue(response(tokenResult).get("access_token"));
            if (token.isBlank()) {
                throw new IllegalStateException("PortOne 액세스 토큰을 발급받지 못했습니다.");
            }

            Map<String, Object> paymentResult = restClient.get()
                    .uri("/payments/{impUid}", impUid)
                    .header("Authorization", token)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            Map<String, Object> payment = response(paymentResult);
            return new PaymentSnapshot(
                    stringValue(payment.get("imp_uid")),
                    stringValue(payment.get("merchant_uid")),
                    stringValue(payment.get("status")),
                    decimalValue(payment.get("amount")));
        } catch (RestClientException e) {
            // 네트워크 오류, 존재하지 않는 imp_uid(404) 등. 원문은 로그에만 남긴다.
            log.warn("PortOne API 호출 실패: {}", e.getMessage());
            throw new BusinessException(ErrorCode.PG_REQUEST_FAILED);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> response(Map<String, Object> result) {
        Object code = result == null ? null : result.get("code");
        Object response = result == null ? null : result.get("response");
        if (!(code instanceof Number number) || number.intValue() != 0 || !(response instanceof Map<?, ?>)) {
            String message = result == null ? "응답이 비어 있습니다." : stringValue(result.get("message"));
            // PG 원문 메시지는 사용자에게 보여주지 않고 로그에만 남긴다.
            log.warn("PortOne API 요청 실패: {}", message);
            throw new BusinessException(ErrorCode.PG_REQUEST_FAILED);
        }
        return (Map<String, Object>) response;
    }

    private String stringValue(Object value) {
        return value == null ? "" : value.toString();
    }

    private BigDecimal decimalValue(Object value) {
        if (value instanceof BigDecimal amount) return amount;
        if (value instanceof Number amount) return BigDecimal.valueOf(amount.doubleValue());
        throw new IllegalStateException("PortOne 결제 응답에 금액 정보가 없습니다.");
    }

    public record PaymentSnapshot(String impUid, String merchantUid, String status, BigDecimal amount) {}
}
