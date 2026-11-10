package kr.co.ticketon.admin.repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Collection;

import kr.co.ticketon.admin.dto.AdminScheduleGradePrice;
import kr.co.ticketon.schedule.entity.PerformanceSchedule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Modifying;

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

    /*
     * 회차 취소 → 좌석 판매 중지 (AdminScheduleSeatService.blockSeats).
     * 일괄 UPDATE 는 @Version 이 자동으로 오르지 않아서 직접 +1 (다른 곳에서 이 좌석을 들고 있으면 저장 시 충돌로 알 수 있게)
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update ScheduleSeat ss
               set ss.status = :blocked,
                   ss.heldMemberId = null,
                   ss.holdExpiresAt = null,
                   ss.updatedAt = :now,
                   ss.version = ss.version + 1
             where ss.schedule.scheduleId = :scheduleId
               and ss.status in :statuses
            """)
    int blockSeats(
            @Param("scheduleId") Long scheduleId,
            @Param("blocked") ScheduleSeatStatus blocked,
            @Param("statuses") List<ScheduleSeatStatus> statuses,
            @Param("now") LocalDateTime now
    );

    /*
     * 같은 홀(세부 공연장) 좌석을 쓰는, 시간이 겹치는 (취소되지 않은) 회차 — 다른 공연 회차 포함.
     * 회차에는 홀 정보가 없어서 "그 회차의 좌석이 어느 홀 좌석인지"로 판단한다
     * 겹침 조건은 existsOverlap 과 같다: 기존.start < 새.end AND 기존.end > 새.start
     */
    @Query("""
            select s
            from PerformanceSchedule s
            where s.status <> :cancelledStatus
              and s.startAt < :endAt
              and s.endAt > :startAt
              and (:excludeScheduleId is null or s.scheduleId <> :excludeScheduleId)
              and exists (select 1 from ScheduleSeat ss
                          where ss.schedule = s and ss.venueSeat.venueId = :placeId)
            order by s.startAt
            """)
    List<PerformanceSchedule> findOverlapInPlace(
            @Param("placeId") String placeId,
            @Param("startAt") LocalDateTime startAt,
            @Param("endAt") LocalDateTime endAt,
            @Param("cancelledStatus") String cancelledStatus,
            @Param("excludeScheduleId") Long excludeScheduleId
    );

    /* 회차가 쓰는 홀(세부 공연장) ID — 좌석이 없는 회차면 빈 목록 */
    @Query("""
            select distinct ss.venueSeat.venueId
            from ScheduleSeat ss
            where ss.schedule.scheduleId = :scheduleId
            """)
    List<String> findPlaceIdsOfSchedule(@Param("scheduleId") Long scheduleId);

    /* 공연의 취소되지 않은 회차들이 좌석을 만든 홀 ID (공연 수정 때 홀 변경 가능 여부 판단) */
    @Query("""
            select distinct ss.venueSeat.venueId
            from ScheduleSeat ss
            where ss.schedule.performance.performanceId = :performanceId
              and ss.schedule.status <> :cancelledStatus
            """)
    List<String> findPlaceIdsOfActiveSchedules(
            @Param("performanceId") String performanceId,
            @Param("cancelledStatus") String cancelledStatus
    );

    /* 회차의 등급별 좌석 수·가격 (회차 수정 화면) */
    @Query("""
            select new kr.co.ticketon.admin.dto.AdminScheduleGradePrice(
                ss.seatGrade, count(ss), min(ss.price), max(ss.price)
            )
            from ScheduleSeat ss
            where ss.schedule.scheduleId = :scheduleId
            group by ss.seatGrade
            order by max(ss.price) desc
            """)
    List<AdminScheduleGradePrice> findGradePrices(@Param("scheduleId") Long scheduleId);

    /*
     * 회차 수정 → 등급 가격 변경 (AdminScheduleSeatService.updatePrices).
     * 수정은 예매·선점이 없을 때만 되지만, 검사 직후 예매가 들어오는 경우를 대비해 BOOKED 좌석은 제외.
     * blockSeats 와 같은 이유로 version 을 직접 +1 (그 사이 이 좌석을 선점하려던 쪽이 충돌로 알 수 있게)
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update ScheduleSeat ss
               set ss.price = :price,
                   ss.updatedAt = :now,
                   ss.version = ss.version + 1
             where ss.schedule.scheduleId = :scheduleId
               and ss.seatGrade = :grade
               and ss.status <> :booked
            """)
    int updatePrice(
            @Param("scheduleId") Long scheduleId,
            @Param("grade") String grade,
            @Param("price") BigDecimal price,
            @Param("booked") ScheduleSeatStatus booked,
            @Param("now") LocalDateTime now
    );
}