package kr.co.ticketon.admin.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/*
 * 관리자 좌석 판매 중지 사유 (admin_seat_block).
 * 지금 판매 중지(BLOCKED)된 좌석만 한 줄씩 → 판매 재개하면 지운다.
 *
 * ScheduleSeat(박지민 님)·Member(곽예림 님) 엔티티와 연관관계 없이 ID 값만 갖는다 (PointHistory 와 같은 방식)
 * 저장·삭제는 상태 조건이 필요해서 AdminSeatBlockRepository 의 네이티브 쿼리로 한다 → 여기는 조회용
 */
@Entity
@Table(name = "admin_seat_block")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AdminSeatBlock {

    @Id
    @Column(name = "schedule_seat_id")
    private Long scheduleSeatId;

    @Column(name = "reason", nullable = false, length = 200)
    private String reason;

    @Column(name = "blocked_by")
    private Long blockedBy;

    @Column(name = "blocked_at", nullable = false)
    private LocalDateTime blockedAt;
}