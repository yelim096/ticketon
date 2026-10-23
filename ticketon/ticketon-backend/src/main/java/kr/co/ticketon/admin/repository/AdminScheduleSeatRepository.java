package kr.co.ticketon.admin.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Collection;

import kr.co.ticketon.schedule.entity.PerformanceSchedule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import kr.co.ticketon.admin.dto.AdminScheduleSeatCount;
import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.seat.entity.ScheduleSeat;
import kr.co.ticketon.seat.entity.ScheduleSeatStatus;

/*
 * 관리자 전용 회차 좌석 "조회" Repository.
 * schedule_seat 생성·변경은 박지민 님 담당 → 여기서는 읽기만 한다.
 */
public interface AdminScheduleSeatRepository extends JpaRepository<ScheduleSeat, Long> {

    /*
     * 회차별 전체 좌석 수 / 남은 좌석 수 (회차 목록 N+1 방지).
     * 남은 좌석 = AVAILABLE + 선점 시간이 지난 HELD
     */
    @Query("""
            select new kr.co.ticketon.admin.dto.AdminScheduleSeatCount(
                ss.schedule.scheduleId,
                count(ss),
                sum(case
                        when ss.status = :available then 1L
                        when ss.status = :held and ss.holdExpiresAt <= :now then 1L
                        else 0L
                    end)
            )
            from ScheduleSeat ss
            where ss.schedule.scheduleId in :scheduleIds
            group by ss.schedule.scheduleId
            """)
    List<AdminScheduleSeatCount> countBySchedules(
            @Param("scheduleIds") List<Long> scheduleIds,
            @Param("available") ScheduleSeatStatus available,
            @Param("held") ScheduleSeatStatus held,
            @Param("now") LocalDateTime now
    );

    /* 예매 완료 좌석 또는 아직 선점 시간이 남은 좌석이 있는지 */
    @Query("""
            select count(ss) > 0
            from ScheduleSeat ss
            where ss.schedule.scheduleId = :scheduleId
              and (ss.status = :booked
                   or (ss.status = :held and ss.holdExpiresAt > :now))
            """)
    boolean existsHeldOrBookedSeat(
            @Param("scheduleId") Long scheduleId,
            @Param("held") ScheduleSeatStatus held,
            @Param("booked") ScheduleSeatStatus booked,
            @Param("now") LocalDateTime now
    );

    /* 결제 대기·예매 확정 예매가 있는지 */
    @Query("""
            select count(b) > 0
            from Booking b
            where b.scheduleId = :scheduleId
              and b.status in :statuses
            """)
    boolean existsActiveBooking(
            @Param("scheduleId") Long scheduleId,
            @Param("statuses") List<BookingStatus> statuses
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