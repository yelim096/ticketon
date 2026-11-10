package kr.co.ticketon.notification.service;

import java.time.LocalDate;
import java.time.ZoneId;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import kr.co.ticketon.global.scheduling.SchedulerLock;
import kr.co.ticketon.notification.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/*
 * 공연 전날 안내 알림. 매일 오전 10시(한국 시간)에 "내일" 회차의 확정 예매 회원에게 보낸다.
 * (@EnableScheduling 은 TicketonApplication 에 이미 있음)
 * 서버가 여러 대여도 SchedulerLock 으로 한 대에서만 보낸다 (같은 알림이 서버 수만큼 가지 않게).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PerformanceReminderScheduler {

    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

    private final NotificationRepository notificationRepository;
    private final SchedulerLock schedulerLock;

    @Scheduled(cron = "0 0 10 * * *", zone = "Asia/Seoul")
    @Transactional
    public void sendTomorrowReminders() {
        // 잠금 안에서 실행 (트랜잭션은 이 메서드의 @Transactional 이 그대로 감싼다)
        schedulerLock.runExclusively("performance-reminder", () -> {
            LocalDate today = LocalDate.now(ZONE);
            int sent = notificationRepository.insertPerformanceReminders(
                    today.plusDays(1).atStartOfDay(),   // 내일 0시부터
                    today.plusDays(2).atStartOfDay(),   // 모레 0시 전까지
                    today.atStartOfDay());              // 오늘 이미 보낸 건 제외
            log.info("공연 전날 안내 알림 {}건", sent);
        });
    }
}