package kr.co.ticketon.admin.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import kr.co.ticketon.performance.entity.Performance;
import kr.co.ticketon.seat.entity.ScheduleSeat;
import kr.co.ticketon.seat.entity.ScheduleSeatStatus;

/*
 * 관리자 공연 삭제 전용 Repository (관리자가 등록한 TO... 공연, 예매가 없을 때만).
 *
 * 다른 팀원 Repository·엔티티는 고치지 않고, 여기서 JPQL 로 조회·삭제한다.
 * 삭제 순서 (외래 키 때문에 자식부터):
 *   회차 좌석(schedule_seat) → 회차(performance_schedule) → 알림(notification) → 이미지(performance_image) → 공연(performance)
 */
public interface AdminPerformanceDeleteRepository extends Repository<Performance, String> {

    /*
     * 이 공연의 회차 좌석을 전부 쓰기 잠금으로 조회.
     * 좌석 선점·예매도 같은 좌석 행을 잠그므로, 삭제가 끝날 때까지 그쪽은 기다렸다가 "없는 좌석"으로 실패한다
     * (검사한 뒤 지우기 전에 누가 예매하는 경우를 막음)
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select ss
            from ScheduleSeat ss
            where ss.schedule.performance.performanceId = :performanceId
            """)
    List<ScheduleSeat> lockSeats(@Param("performanceId") String performanceId);

    /* 예매가 1건이라도 있는지 (취소·만료 포함 → 결제·환불 기록이 연결돼 있어서 지우면 안 됨) */
    @Query("""
            select count(b) > 0
            from Booking b
            where b.scheduleId in (
                select s.scheduleId
                from PerformanceSchedule s
                where s.performance.performanceId = :performanceId)
            """)
    boolean existsBooking(@Param("performanceId") String performanceId);

    /* 지금 누가 선점 중인 좌석(선점 시간이 아직 남은 HELD)이 있는지 */
    @Query("""
            select count(ss) > 0
            from ScheduleSeat ss
            where ss.schedule.performance.performanceId = :performanceId
              and ss.status = :held
              and ss.holdExpiresAt > :now
            """)
    boolean existsActiveHold(@Param("performanceId") String performanceId,
                             @Param("held") ScheduleSeatStatus held,
                             @Param("now") LocalDateTime now);

    // ===================== 삭제 (자식 → 부모 순서) =====================

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            delete from ScheduleSeat ss
            where ss.schedule.scheduleId in (
                select s.scheduleId
                from PerformanceSchedule s
                where s.performance.performanceId = :performanceId)
            """)
    int deleteSeats(@Param("performanceId") String performanceId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            delete from PerformanceSchedule s
            where s.performance.performanceId = :performanceId
            """)
    int deleteSchedules(@Param("performanceId") String performanceId);

    /* 알림은 엔티티가 없어서 SQL 로 (공연 알림이 없으면 0건) */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "delete from notification where performance_id = :performanceId", nativeQuery = true)
    int deleteNotifications(@Param("performanceId") String performanceId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            delete from PerformanceImage i
            where i.performanceId = :performanceId
            """)
    int deleteImages(@Param("performanceId") String performanceId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            delete from Performance p
            where p.performanceId = :performanceId
            """)
    int deletePerformance(@Param("performanceId") String performanceId);
}