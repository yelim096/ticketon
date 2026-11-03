package kr.co.ticketon.notification.service;

import java.time.LocalDateTime;
import java.time.ZoneId;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import kr.co.ticketon.notification.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/*
 * 오래된 알림 정리. 매일 새벽 3시에 한 번
 * - 읽은 알림: 30일 지나면 삭제
 * - 안 읽은 알림: 90일 지나면 삭제 (오래 접속하지 않은 회원 알림이 계속 쌓이지 않게)
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationCleanupScheduler {

    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
    private static final long READ_KEEP_DAYS = 30;
    private static final long UNREAD_KEEP_DAYS = 90;

    private final NotificationRepository notificationRepository;

    @Scheduled(cron = "0 0 3 * * *", zone = "Asia/Seoul")
    @Transactional
    public void deleteOldNotifications() {
        LocalDateTime now = LocalDateTime.now(ZONE);
        int deleted = notificationRepository.deleteOld(now.minusDays(READ_KEEP_DAYS), now.minusDays(UNREAD_KEEP_DAYS));
        if (deleted > 0) {
            log.info("오래된 알림 {}건 삭제", deleted);
        }
    }
}