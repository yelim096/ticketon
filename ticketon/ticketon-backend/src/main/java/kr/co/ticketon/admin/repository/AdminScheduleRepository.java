package kr.co.ticketon.admin.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Collection;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import kr.co.ticketon.schedule.entity.PerformanceSchedule;

/*
 * 관리자 전용 회차 Repository.
 * 수정·취소는 @Modifying UPDATE 쿼리로 처리한다.
 */
public interface AdminScheduleRepository extends JpaRepository<PerformanceSchedule, Long> {

    /* 공연 하나의 회차 목록 (시작 시간 순) */
    @Query("""
            select s
            from PerformanceSchedule s
            where s.performance.performanceId = :performanceId
            order by s.startAt
            """)
    List<PerformanceSchedule> findByPerformanceId(@Param("performanceId") String performanceId);

    /*
     * 같은 공연장에서 시간이 겹치는 (취소되지 않은) 회차가 있는지.
     * 겹침 조건: 기존.start < 새.end  AND  기존.end > 새.start
     * excludeScheduleId: 수정할 때 자기 자신은 빼기 위해 사용 (등록 시에는 null)
     */
    @Query("""
            select count(s) > 0
            from PerformanceSchedule s
            where s.venue.venueId = :venueId
              and s.status <> :cancelledStatus
              and s.startAt < :endAt
              and s.endAt > :startAt
              and (:excludeScheduleId is null or s.scheduleId <> :excludeScheduleId)
            """)
    boolean existsOverlap(
            @Param("venueId") String venueId,
            @Param("startAt") LocalDateTime startAt,
            @Param("endAt") LocalDateTime endAt,
            @Param("cancelledStatus") String cancelledStatus,
            @Param("excludeScheduleId") Long excludeScheduleId
    );

    /*
     * 회차 시간 변경 — 취소되지 않은 회차만.
     * TODO(좌석 연동): "선점·예매 좌석이 없을 때만" 조건(not exists ScheduleSeat ...) 추가
     * @return 실제로 바뀐 행 수 (1: 성공, 0: 이미 취소됨)
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update PerformanceSchedule s
               set s.startAt = :startAt,
                   s.endAt = :endAt,
                   s.bookingOpenAt = :bookingOpenAt,
                   s.bookingCloseAt = :bookingCloseAt
             where s.scheduleId = :scheduleId
               and s.status <> :cancelledStatus
            """)
    int updateTimes(
            @Param("scheduleId") Long scheduleId,
            @Param("startAt") LocalDateTime startAt,
            @Param("endAt") LocalDateTime endAt,
            @Param("bookingOpenAt") LocalDateTime bookingOpenAt,
            @Param("bookingCloseAt") LocalDateTime bookingCloseAt,
            @Param("cancelledStatus") String cancelledStatus
    );

    /*
     * 회차 취소 — 취소되지 않은 회차만.
     * TODO(좌석 연동): "선점·예매 좌석이 없을 때만" 조건 추가
     * @return 실제로 바뀐 행 수 (1: 성공, 0: 이미 취소됨)
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update PerformanceSchedule s
               set s.status = :cancelledStatus
             where s.scheduleId = :scheduleId
               and s.status <> :cancelledStatus
            """)
    int cancel(
            @Param("scheduleId") Long scheduleId,
            @Param("cancelledStatus") String cancelledStatus
    );

    /* 여러 회차 + 공연 + 공연장을 한 번에 (예매 목록·상세에서 공연명·공연장 표시용) */
    @Query("""
            select s
            from PerformanceSchedule s
            join fetch s.performance
            join fetch s.venue
            where s.scheduleId in :scheduleIds
            """)
    List<PerformanceSchedule> findWithPerformanceByIdIn(@Param("scheduleIds") Collection<Long> scheduleIds);
}