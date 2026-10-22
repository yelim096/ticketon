package kr.co.ticketon.schedule.entity;

import jakarta.persistence.*;
import kr.co.ticketon.performance.entity.Performance;
import kr.co.ticketon.venue.entity.Venue;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;

@Entity
@Table(name = "performance_schedule")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PerformanceSchedule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "schedule_id")
    private Long scheduleId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "performance_id", nullable = false)
    private Performance performance;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "venue_id", nullable = false)
    private Venue venue;

    @Column(name = "start_at", nullable = false)
    private LocalDateTime startAt;

    @Column(name = "end_at", nullable = false)
    private LocalDateTime endAt;

    @Column(name = "booking_open_at")
    private LocalDateTime bookingOpenAt;

    @Column(name = "booking_close_at")
    private LocalDateTime bookingCloseAt;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Builder
    public PerformanceSchedule(Performance performance, Venue venue, LocalDateTime startAt,
                               LocalDateTime endAt, LocalDateTime bookingOpenAt,
                               LocalDateTime bookingCloseAt, String status) {
        this.performance = performance;
        this.venue = venue;
        this.startAt = startAt;
        this.endAt = endAt;
        this.bookingOpenAt = bookingOpenAt;
        this.bookingCloseAt = bookingCloseAt;
        this.status = status != null ? status : "SCHEDULED";
    }

}