package kr.co.ticketon.auth.service;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import kr.co.ticketon.global.config.AsyncConfig;
import kr.co.ticketon.member.entity.VerificationType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 인증번호 실제 발송 (별도 스레드).
 *
 * VerificationService.send() 가 인증번호를 DB 에 저장(커밋)한 뒤 deliverAsync() 를 부른다.
 * - 화면은 발송 결과를 기다리지 않는다 → 메일·문자 서버가 느려도 '인증번호 받기' 응답이 바로 나간다
 * - 일시 오류(네트워크·SMTP 지연)는 잠깐 쉬었다가 최대 MAX_ATTEMPTS 번까지 다시 보낸다
 * - 끝내 실패하면 오류 로그만 남긴다. 사용자는 재전송 대기시간(60초) 뒤 '다시 받기'로 새 번호를 받는다
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VerificationCodeDelivery {

    static final int MAX_ATTEMPTS = 3;
    private static final long[] BACKOFF_MILLIS = {1_000L, 3_000L};

    private final EmailVerificationSender emailSender;
    private final SmsVerificationSender smsSender;

    @Async(AsyncConfig.VERIFICATION_EXECUTOR)
    public void deliverAsync(VerificationType type, String target, String code) {
        deliver(type, target, code);
    }

    /** 실제 발송 + 재시도. 테스트에서 바로 부를 수 있게 분리했다 */
    boolean deliver(VerificationType type, String target, String code) {
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                if (type == VerificationType.EMAIL) {
                    emailSender.send(target, code);
                } else {
                    smsSender.send(target, code);
                }
                if (attempt > 1) {
                    log.info("인증번호 발송 성공 ({}번째 시도): type={}", attempt, type);
                }
                return true;
            } catch (RuntimeException e) {
                if (attempt == MAX_ATTEMPTS) {
                    // 받는 사람 주소·번호는 개인정보라 로그에 남기지 않는다
                    log.error("[AUDIT] 인증번호 발송 최종 실패 ({}회 시도): type={}", MAX_ATTEMPTS, type, e);
                    return false;
                }
                log.warn("인증번호 발송 실패, 다시 시도합니다 ({}/{}): type={}, 원인={}",
                        attempt, MAX_ATTEMPTS, type, e.getMessage());
                pause(BACKOFF_MILLIS[attempt - 1]);
            }
        }
        return false;
    }

    /** 다음 시도 전 잠깐 쉰다 (테스트에서는 0 으로 바꿔 빠르게 돌린다) */
    void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
