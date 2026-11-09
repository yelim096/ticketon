package kr.co.ticketon.seat.captcha;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 좌석·보안문자 요청의 분당 횟수 제한 (메모리, 슬라이딩 윈도우).
 * 서버 재시작 시 초기화되고, 서버를 여러 대 쓰면 서버마다 따로 센다.
 */
@Component
public class SeatRateLimiter {

    private static final long WINDOW_MILLIS = 60_000L;

    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();

    /** 한도 안이면 이번 요청을 기록하고 true, 한도를 넘으면 기록하지 않고 false. */
    public boolean tryAcquire(String key, int limit) {
        long now = System.currentTimeMillis();
        Deque<Long> deque = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (deque) {
            while (!deque.isEmpty() && now - deque.peekFirst() >= WINDOW_MILLIS) {
                deque.pollFirst();
            }
            if (deque.size() >= limit) {
                return false;
            }
            deque.addLast(now);
            return true;
        }
    }

    /** 보안문자를 다시 통과한 뒤 바로 막히지 않도록 해당 키의 기록을 지운다. */
    public void reset(String key) {
        hits.remove(key);
    }

    /** 오래된 기록을 60초마다 정리한다. */
    @Scheduled(fixedDelay = 60_000L)
    public void cleanup() {
        long now = System.currentTimeMillis();
        hits.entrySet().removeIf(entry -> {
            Deque<Long> deque = entry.getValue();
            synchronized (deque) {
                return deque.isEmpty() || now - deque.peekLast() >= WINDOW_MILLIS;
            }
        });
    }
}
