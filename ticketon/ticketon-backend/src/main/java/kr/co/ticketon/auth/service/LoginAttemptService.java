package kr.co.ticketon.auth.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 아이디별 로그인 실패 횟수 (서버 메모리).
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

    /** 아이디 → 실패 횟수 */
    private final Map<String, Integer> failureCounts = new ConcurrentHashMap<>();
    /** 아이디 → 마지막 실패 시각 */
    private final Map<String, Instant> lastFailedAts = new ConcurrentHashMap<>();

    public boolean isCaptchaRequired(String loginId) {
        if (isStale(loginId, Instant.now())) {
            reset(loginId);
            return false;
        }
        return failureCounts.getOrDefault(loginId, 0) >= captchaThreshold;
    }

    /** @return 누적 실패 횟수 */
    public synchronized int recordFailure(String loginId) {
        Instant now = Instant.now();
        if (isStale(loginId, now)) {
            reset(loginId);
        }
        int count = failureCounts.merge(loginId, 1, Integer::sum);
        lastFailedAts.put(loginId, now);
        return count;
    }

    public int getCaptchaThreshold() {
        return captchaThreshold;
    }

    public void reset(String loginId) {
        failureCounts.remove(loginId);
        lastFailedAts.remove(loginId);
    }

    @Scheduled(fixedDelay = 600_000)
    public void removeStale() {
        Instant now = Instant.now();
        lastFailedAts.keySet().removeIf(loginId -> {
            boolean stale = isStale(loginId, now);
            if (stale) {
                failureCounts.remove(loginId);
            }
            return stale;
        });
    }

    private boolean isStale(String loginId, Instant now) {
        Instant lastFailedAt = lastFailedAts.get(loginId);
        return lastFailedAt != null && !now.isBefore(lastFailedAt.plus(failureReset));
    }
}
