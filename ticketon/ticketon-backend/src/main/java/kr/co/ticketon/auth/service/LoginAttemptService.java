package kr.co.ticketon.auth.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 이메일별 로그인 실패 횟수 (서버 메모리).
 * 실패가 captchaThreshold 이상이면 보안문자를 요구하고, 로그인 성공 또는 failureReset 경과 시 초기화한다.
 */
@Component
public class LoginAttemptService {

    /** 로그인 실패가 이 횟수 이상이면 보안문자 요구 (app.login.captcha-threshold) */
    @Value("${app.login.captcha-threshold}")
    private int captchaThreshold;

    /** 마지막 실패 후 이 시간이 지나면 실패 횟수 초기화 (app.login.failure-reset) */
    @Value("${app.login.failure-reset}")
    private Duration failureReset;

    /** 이메일 → 실패 횟수 */
    private final Map<String, Integer> failureCounts = new ConcurrentHashMap<>();
    /** 이메일 → 마지막 실패 시각 */
    private final Map<String, Instant> lastFailedAts = new ConcurrentHashMap<>();

    public boolean isCaptchaRequired(String email) {
        if (isStale(email, Instant.now())) {
            reset(email);
            return false;
        }
        return failureCounts.getOrDefault(email, 0) >= captchaThreshold;
    }

    /** @return 누적 실패 횟수 */
    public synchronized int recordFailure(String email) {
        Instant now = Instant.now();
        if (isStale(email, now)) {
            reset(email);
        }
        int count = failureCounts.merge(email, 1, Integer::sum);
        lastFailedAts.put(email, now);
        return count;
    }

    public int getCaptchaThreshold() {
        return captchaThreshold;
    }

    public void reset(String email) {
        failureCounts.remove(email);
        lastFailedAts.remove(email);
    }

    @Scheduled(fixedDelay = 600_000)
    public void removeStale() {
        Instant now = Instant.now();
        lastFailedAts.keySet().removeIf(email -> {
            boolean stale = isStale(email, now);
            if (stale) {
                failureCounts.remove(email);
            }
            return stale;
        });
    }

    private boolean isStale(String email, Instant now) {
        Instant lastFailedAt = lastFailedAts.get(email);
        return lastFailedAt != null && !now.isBefore(lastFailedAt.plus(failureReset));
    }
}
