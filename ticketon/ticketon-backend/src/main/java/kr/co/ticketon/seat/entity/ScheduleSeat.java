/*
package kr.co.ticketon.seat.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import kr.co.ticketon.member.entity.Member;
import kr.co.ticketon.schedule.entity.PerformanceSchedule;

@Entity
@Table(name = "schedule_seat")
public class ScheduleSeat {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "schedule_seat_id")
    private Long scheduleSeatId;

    // 공연 회차
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "schedule_id", nullable = false)
    private PerformanceSchedule schedule;

    // 실제 공연장 좌석
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "venue_seat_id", nullable = false)
    private VenueSeat venueSeat;

    // 해당 회차에서 적용되는 좌석 등급
    @Column(name = "seat_grade", nullable = false, length = 20)
    private String seatGrade;

    // 해당 회차에서 적용되는 좌석 가격
    @Column(name = "price", nullable = false, precision = 12, scale = 0)
    private BigDecimal price;

    // 좌석 예매 상태
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ScheduleSeatStatus status = ScheduleSeatStatus.AVAILABLE;

    // 좌석을 임시 선점한 회원
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "held_member_id")
    private Member heldMember;

    // 임시 선점 만료 시각
    @Column(name = "hold_expires_at")
    private LocalDateTime holdExpiresAt;

    // 동시성 제어를 위한 버전
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected ScheduleSeat() {
        // JPA 기본 생성자
    }

    public ScheduleSeat(
            PerformanceSchedule schedule,
            VenueSeat venueSeat,
            String seatGrade,
            BigDecimal price
    ) {
        this.schedule = schedule;
        this.venueSeat = venueSeat;
        this.seatGrade = seatGrade;
        this.price = price;
        this.status = ScheduleSeatStatus.AVAILABLE;
    }

    public Long getScheduleSeatId() {
        return scheduleSeatId;
    }

    public PerformanceSchedule getSchedule() {
        return schedule;
    }

    public VenueSeat getVenueSeat() {
        return venueSeat;
    }

    public String getSeatGrade() {
        return seatGrade;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public ScheduleSeatStatus getStatus() {
        return status;
    }

    public Member getHeldMember() {
        return heldMember;
    }

    public LocalDateTime getHoldExpiresAt() {
        return holdExpiresAt;
    }

    public Long getVersion() {
        return version;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    // 좌석 임시 선점
    public void hold(Member member, LocalDateTime expiresAt) {
        this.status = ScheduleSeatStatus.HELD;
        this.heldMember = member;
        this.holdExpiresAt = expiresAt;
    }

    // 좌석 선점 해제
    public void releaseHold() {
        this.status = ScheduleSeatStatus.AVAILABLE;
        this.heldMember = null;
        this.holdExpiresAt = null;
    }
}
*/


package kr.co.ticketon.seat.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(
        name = "schedule_seat",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_schedule_seat",
                        columnNames = {"schedule_id", "venue_seat_id"}
                )
        }
)
public class ScheduleSeat {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "schedule_seat_id")
    private Long scheduleSeatId;

    // PerformanceSchedule 엔티티 대신 ID만 저장
    @Column(name = "schedule_id", nullable = false)
    private Long scheduleId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "venue_seat_id", nullable = false)
    private VenueSeat venueSeat;

    @Column(name = "seat_grade", nullable = false)
    private String seatGrade;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ScheduleSeatStatus status = ScheduleSeatStatus.AVAILABLE;

    // Member 엔티티 대신 회원 ID만 저장
    @Column(name = "held_member_id")
    private Long heldMemberId;

    @Column(name = "hold_expires_at")
    private LocalDateTime holdExpiresAt;

    @Version
    @Column(nullable = false)
    private Long version;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected ScheduleSeat() {
    }

    public ScheduleSeat(
            Long scheduleId,
            VenueSeat venueSeat,
            String seatGrade,
            BigDecimal price
    ) {
        this.scheduleId = scheduleId;
        this.venueSeat = venueSeat;
        this.seatGrade = seatGrade;
        this.price = price;
        this.status = ScheduleSeatStatus.AVAILABLE;
    }

    public void hold(Long memberId, LocalDateTime expiresAt) {
        this.status = ScheduleSeatStatus.HELD;
        this.heldMemberId = memberId;
        this.holdExpiresAt = expiresAt;
    }

    public void releaseHold() {
        this.status = ScheduleSeatStatus.AVAILABLE;
        this.heldMemberId = null;
        this.holdExpiresAt = null;
    }

    public Long getScheduleSeatId() {
        return scheduleSeatId;
    }

    public Long getScheduleId() {
        return scheduleId;
    }

    public VenueSeat getVenueSeat() {
        return venueSeat;
    }

    public String getSeatGrade() {
        return seatGrade;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public ScheduleSeatStatus getStatus() {
        return status;
    }

    public Long getHeldMemberId() {
        return heldMemberId;
    }

    public LocalDateTime getHoldExpiresAt() {
        return holdExpiresAt;
    }

    public Long getVersion() {
        return version;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
