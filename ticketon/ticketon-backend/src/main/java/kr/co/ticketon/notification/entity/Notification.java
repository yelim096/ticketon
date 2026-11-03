package kr.co.ticketon.notification.entity;

import java.time.LocalDateTime;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/*
 * 회원 알림 (notification 테이블, 이미 공용 DB 에 있음 → DB 변경 없음).
 * 회원·공연은 엔티티 연관 대신 ID 값만 갖는다 → 다른 팀원 엔티티(Member·Performance)에 묶이지 않고,
 * 알림 목록을 읽을 때 회원·공연 테이블을 같이 읽지 않아도 된다
 */
@Entity
@Table(name = "notification")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "notification_id")
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    /* 공연 관련 알림이면 공연 ID (mt20id), 아니면 null */
    @Column(name = "performance_id", length = 20)
    private String performanceId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "type", nullable = false, length = 30)
    private NotificationType type;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "message", nullable = false, length = 1000)
    private String message;

    @Column(name = "is_read", nullable = false)
    private boolean read;

    @Column(name = "sent_at")
    private LocalDateTime sentAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private Notification(Long memberId, String performanceId, NotificationType type, String title, String message) {
        this.memberId = memberId;
        this.performanceId = performanceId;
        this.type = type;
        this.title = cut(title, 200);
        this.message = cut(message, 1000);
        this.read = false;
        this.sentAt = LocalDateTime.now();
    }

    public static Notification of(Long memberId, String performanceId, NotificationType type,
                                  String title, String message) {
        return new Notification(memberId, performanceId, type, title, message);
    }

    public void markRead() {
        this.read = true;
    }

    /* 컬럼 길이보다 길면 잘라서 저장 (공연명이 아주 길어도 INSERT 오류가 나지 않게) */
    private static String cut(String value, int max) {
        if (value == null) return "";
        return value.length() <= max ? value : value.substring(0, max - 1) + "…";
    }
}