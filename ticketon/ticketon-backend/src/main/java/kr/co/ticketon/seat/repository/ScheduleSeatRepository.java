package kr.co.ticketon.seat.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.QueryHint;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import jakarta.persistence.LockModeType;
import kr.co.ticketon.seat.entity.ScheduleSeat;
import kr.co.ticketon.seat.entity.ScheduleSeatStatus;

@Repository
public interface ScheduleSeatRepository
        extends JpaRepository<ScheduleSeat, Long> {

    /**
     * 특정 공연 회차의 모든 좌석 조회
     */
    List<ScheduleSeat> findAllBySchedule_ScheduleId(Long scheduleId);

    /**
     * 특정 공연 회차의 좌석을 상태별로 조회
     */
    List<ScheduleSeat> findAllBySchedule_ScheduleIdAndStatus(
            Long scheduleId,
            ScheduleSeatStatus status
    );

    /**
     * 특정 공연 회차와 실제 공연장 좌석 ID로 조회
     */
    Optional<ScheduleSeat> findBySchedule_ScheduleIdAndVenueSeat_VenueSeatId(
            Long scheduleId,
            Long venueSeatId
    );

    /**
     * 좌석 하나를 비관적 쓰기 잠금으로 조회
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "3000"))
    @Query("""
            SELECT s
            FROM ScheduleSeat s
            WHERE s.scheduleSeatId = :scheduleSeatId
            """)
    Optional<ScheduleSeat> findByIdWithLock(
            @Param("scheduleSeatId") Long scheduleSeatId
    );

    /**
     * 여러 좌석을 ID 오름차순으로 잠금 조회
     *
     * 조회 순서를 일정하게 유지해 데드락 위험을 줄인다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "1000"))
    @Query("""
            SELECT s
            FROM ScheduleSeat s
            WHERE s.scheduleSeatId IN :scheduleSeatIds
            ORDER BY s.scheduleSeatId ASC
            """)
    List<ScheduleSeat> findAllByIdsWithLock(
            @Param("scheduleSeatIds") List<Long> scheduleSeatIds
    );

    List<ScheduleSeat> findAllByHeldMemberIdAndStatusAndHoldExpiresAtAfter(
            Long heldMemberId,
            ScheduleSeatStatus status,
            LocalDateTime now
    );

    // 만료 선점 조회
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "1000"))
    @Query("""
        SELECT s FROM ScheduleSeat s
        WHERE s.status = :status
          AND s.holdExpiresAt IS NOT NULL
          AND s.holdExpiresAt <= :now
        ORDER BY s.scheduleSeatId ASC
        """)
    List<ScheduleSeat> findExpiredHoldsWithLock(
            @Param("status") ScheduleSeatStatus status,
            @Param("now") LocalDateTime now,
            Limit limit);
}
