
package kr.co.ticketon.event.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "event")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@DynamicUpdate
public class Event {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "event_id")
    private Long eventId;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "image_url", length = 500)
    private String imageUrl;

    @Column(name = "start_at", nullable = false, columnDefinition = "datetime(3)")
    private LocalDateTime startAt;

    @Column(name = "end_at", nullable = false, columnDefinition = "datetime(3)")
    private LocalDateTime endAt;

    @Column(name = "status", nullable = false, length = 20)
    private String status = "UPCOMING";

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false,
            columnDefinition = "datetime(3)")
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false,
            columnDefinition = "datetime(3)")
    private LocalDateTime updatedAt;

    public Event(
            String title,
            String description,
            String imageUrl,
            LocalDateTime startAt,
            LocalDateTime endAt
    ) {
        this.title = title;
        this.description = description;
        this.imageUrl = imageUrl;
        this.startAt = startAt;
        this.endAt = endAt;
        this.status = "UPCOMING";
    }

    public Event(
            String title,
            String description,
            String imageUrl,
            LocalDateTime startAt,
            LocalDateTime endAt,
            String status
    ) {
        this(title, description, imageUrl, startAt, endAt);

        if (status != null && !status.isBlank()) {
            this.status = status;
        }
    }

    public void update(
            String title,
            String description,
            String imageUrl,
            LocalDateTime startAt,
            LocalDateTime endAt,
            String status
    ) {
        this.title = title;
        this.description = description;
        this.imageUrl = imageUrl;
        this.startAt = startAt;
        this.endAt = endAt;

        if (status != null && !status.isBlank()) {
            this.status = status;
        }
    }

    /**
     * 운영 기간에 따라 이벤트 상태 갱신
     */
    public void updateStatus(String status) {
        if (status != null && !status.equals(this.status)) {
            this.status = status;
        }
    }
}
