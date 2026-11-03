package kr.co.ticketon.notification.dto;

import java.time.LocalDateTime;

import kr.co.ticketon.notification.entity.Notification;
import kr.co.ticketon.notification.entity.NotificationType;

/* 알림 한 건 (회원 화면) */
public record NotificationResponse(
        Long id,
        NotificationType type,
        String title,
        String message,
        String link,                // 누르면 이동할 화면 (종류별, 공연 상세면 공연 ID 포함)
        String posterUrl,           // 공연 관련 알림이면 공연 포스터 (작은 이미지용), 없으면 null
        LocalDateTime firstStartAt, // 공연 관련 알림이면 첫 공연 시각 (선호 장르 팝업 D-day 표시), 없으면 null
        boolean read,
        LocalDateTime createdAt
) {
    public static NotificationResponse from(Notification n, PosterRow info) {
        return new NotificationResponse(n.getId(), n.getType(), n.getTitle(), n.getMessage(),
                n.getType().linkFor(n.getPerformanceId()),
                info == null ? null : info.getPosterUrl(),
                info == null ? null : info.getFirstStartAt(),
                n.isRead(), n.getCreatedAt());
    }
}