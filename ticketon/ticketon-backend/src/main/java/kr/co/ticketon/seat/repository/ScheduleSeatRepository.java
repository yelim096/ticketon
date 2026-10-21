/*

package kr.co.ticketon.seat.repository;

import jakarta.persistence.LockModeType;

import kr.co.ticketon.seat.entity.ScheduleSeat;
import kr.co.ticketon.seat.entity.ScheduleSeatStatus;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ScheduleSeatRepository
        extends JpaRepository<ScheduleSeat, Long> {

    // 특정 공연 회차의 전체 좌석 조회
    List<ScheduleSeat> findAllBySchedule_ScheduleId(Long scheduleId);

    // 특정 공연 회차의 상태별 좌석 조회
    List<ScheduleSeat> findAllBySchedule_ScheduleIdAndStatus(
            Long scheduleId,
            ScheduleSeatStatus status
    );

    // 특정 회차의 특정 물리 좌석 조회
    Optional<ScheduleSeat>
    findBySchedule_ScheduleIdAndVenueSeat_VenueSeatId(
            Long scheduleId,
            Long venueSeatId
    );

    // 좌석 ID로 비관적 쓰기 락을 적용하여 조회
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT ss
            FROM ScheduleSeat ss
            WHERE ss.scheduleSeatId = :scheduleSeatId
            """)
    Optional<ScheduleSeat> findByIdWithLock(
            @Param("scheduleSeatId") Long scheduleSeatId
    );

    // 회차 ID와 물리 좌석 ID로 비관적 쓰기 락을 적용하여 조회
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT ss
            FROM ScheduleSeat ss
            WHERE ss.schedule.scheduleId = :scheduleId
              AND ss.venueSeat.venueSeatId = :venueSeatId
            """)
    Optional<ScheduleSeat> findByScheduleAndVenueSeatWithLock(
            @Param("scheduleId") Long scheduleId,
            @Param("venueSeatId") Long venueSeatId
    );
}
*/


package kr.co.ticketon.seat.repository;

import kr.co.ticketon.seat.entity.ScheduleSeat;
import kr.co.ticketon.seat.entity.ScheduleSeatStatus;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ScheduleSeatRepository
        extends JpaRepository<ScheduleSeat, Long> {

    List<ScheduleSeat> findAllByScheduleId(Long scheduleId);

    List<ScheduleSeat> findAllByScheduleIdAndStatus(
            Long scheduleId,
            ScheduleSeatStatus status
    );

    Optional<ScheduleSeat> findByScheduleIdAndVenueSeat_VenueSeatId(
            Long scheduleId,
            Long venueSeatId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT ss
        FROM ScheduleSeat ss
        WHERE ss.scheduleSeatId = :scheduleSeatId
        """)
    Optional<ScheduleSeat> findByIdWithLock(
            @Param("scheduleSeatId") Long scheduleSeatId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT ss
        FROM ScheduleSeat ss
        WHERE ss.scheduleId = :scheduleId
          AND ss.venueSeat.venueSeatId = :venueSeatId
        """)
    Optional<ScheduleSeat> findByScheduleAndVenueSeatWithLock(
            @Param("scheduleId") Long scheduleId,
            @Param("venueSeatId") Long venueSeatId
    );
}
