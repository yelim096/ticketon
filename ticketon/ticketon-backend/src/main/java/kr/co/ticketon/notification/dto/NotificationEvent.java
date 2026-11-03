package kr.co.ticketon.notification.dto;

import kr.co.ticketon.notification.entity.NotificationType;

/*
 * "알림을 만들어 달라"는 이벤트.
 * 알림이 필요한 곳에서 ApplicationEventPublisher.publishEvent(new NotificationEvent(...)) 만 부르면
 * NotificationEventListener 가 원래 작업이 커밋된 뒤에 알림을 저장한다.
 * → 알림 저장이 실패해도 원래 작업(환불·답변 등)은 영향을 받지 않고, 원래 작업이 롤백되면 알림도 안 생긴다
 */
public record NotificationEvent(
        Long memberId,
        NotificationType type,
        String title,
        String message,
        String performanceId    // 공연과 관계없는 알림이면 null
) {
    public static NotificationEvent of(Long memberId, NotificationType type, String title, String message) {
        return new NotificationEvent(memberId, type, title, message, null);
    }
}