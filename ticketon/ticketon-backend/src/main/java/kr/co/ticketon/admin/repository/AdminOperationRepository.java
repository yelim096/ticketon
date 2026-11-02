package kr.co.ticketon.admin.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import kr.co.ticketon.admin.dto.AdminAttentionSchedule;
import kr.co.ticketon.admin.dto.AdminScheduleStatusCount;
import kr.co.ticketon.admin.dto.AdminScheduleTicketCount;
import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.schedule.entity.PerformanceSchedule;
import kr.co.ticketon.ticket.entity.TicketStatus;

/*
 * 관리자 대시보드 "오늘 운영" 조회 전용 (읽기만).
 * 회차·좌석·예매·티켓 엔티티는 다른 팀원 것 → 조회 쿼리만 둔다.
 * 회차 목록 → 좌석 집계 → 티켓 집계를 회차 ID 묶음(IN)으로 한 번씩만 조회해서 N+1 이 없다
 */
public interface AdminOperationRepository extends JpaRepository<PerformanceSchedule, Long> {

    /* 기간 안에 시작하는 회차 (취소 제외) + 공연·공연장 */
    @Query("""
            select s
            from PerformanceSchedule s
            join fetch s.performance
            join fetch s.venue
            where s.startAt >= :from and s.startAt < :to
              and s.status <> :cancelledStatus
            order by s.startAt, s.scheduleId
            """)
    List<PerformanceSchedule> findStartingBetween(@Param("from") LocalDateTime from,
                                                  @Param("to") LocalDateTime to,
                                                  @Param("cancelledStatus") String cancelledStatus,
                                                  Pageable pageable);

    /* 회차별·상태별 좌석 수 */
    @Query("""
            select new kr.co.ticketon.admin.dto.AdminScheduleStatusCount(ss.schedule.scheduleId, ss.status, count(ss))
            from ScheduleSeat ss
            where ss.schedule.scheduleId in :scheduleIds
            group by ss.schedule.scheduleId, ss.status
            """)
    List<AdminScheduleStatusCount> countSeatsByStatus(@Param("scheduleIds") Collection<Long> scheduleIds);

    /*
     * 회차별 티켓 수 (취소 제외) + 입장 완료 수.
     * count(case ... then 1 end) : 조건이 아니면 null → count 에서 빠짐 (AdminTicketRepository.findTodayEntries 와 같은 방식)
     */
    @Query("""
            select new kr.co.ticketon.admin.dto.AdminScheduleTicketCount(
                ss.schedule.scheduleId,
                count(t),
                count(case when t.status = :used then 1 end))
            from Ticket t
            join BookingSeat bs on bs.bookingSeatId = t.bookingSeatId
            join bs.scheduleSeat ss
            where ss.schedule.scheduleId in :scheduleIds
              and t.status <> :cancelled
            group by ss.schedule.scheduleId
            """)
    List<AdminScheduleTicketCount> countTickets(@Param("scheduleIds") Collection<Long> scheduleIds,
                                                @Param("used") TicketStatus used,
                                                @Param("cancelled") TicketStatus cancelled);

    /* 결제 대기 예매 수 */
    @Query("select count(b) from Booking b where b.status = :pending")
    long countByBookingStatus(@Param("pending") BookingStatus pending);

    /*
     * 취소한 회차인데 확정 예매가 남은 회차 (일괄 환불이 일부 실패했거나 아직 안 끝남).
     * Booking 은 회차를 ID 값(scheduleId)으로만 가져서 엔티티 조인 대신 on 조건으로 묶는다
     */
    @Query("""
            select new kr.co.ticketon.admin.dto.AdminAttentionSchedule(
                s.scheduleId, p.performanceId, p.prfnm, s.startAt, 'REFUND_REMAINING', count(b))
            from PerformanceSchedule s
            join s.performance p
            join Booking b on b.scheduleId = s.scheduleId
            where s.status = :cancelledStatus
              and b.status = :confirmed
            group by s.scheduleId, p.performanceId, p.prfnm, s.startAt
            order by s.startAt
            """)
    List<AdminAttentionSchedule> findRefundRemaining(@Param("cancelledStatus") String cancelledStatus,
                                                     @Param("confirmed") BookingStatus confirmed,
                                                     Pageable pageable);

    @Query("""
            select count(distinct s.scheduleId)
            from PerformanceSchedule s
            join Booking b on b.scheduleId = s.scheduleId
            where s.status = :cancelledStatus
              and b.status = :confirmed
            """)
    long countRefundRemaining(@Param("cancelledStatus") String cancelledStatus,
                              @Param("confirmed") BookingStatus confirmed);

    /* 곧 시작하는데 좌석이 하나도 없는 회차 (회원이 예매할 수 없음) */
    @Query("""
            select new kr.co.ticketon.admin.dto.AdminAttentionSchedule(
                s.scheduleId, p.performanceId, p.prfnm, s.startAt, 'NO_SEATS', 0L)
            from PerformanceSchedule s
            join s.performance p
            where s.status <> :cancelledStatus
              and s.startAt >= :from and s.startAt < :to
              and not exists (select 1 from ScheduleSeat ss where ss.schedule = s)
            order by s.startAt
            """)
    List<AdminAttentionSchedule> findWithoutSeats(@Param("from") LocalDateTime from,
                                                  @Param("to") LocalDateTime to,
                                                  @Param("cancelledStatus") String cancelledStatus,
                                                  Pageable pageable);

    @Query("""
            select count(s)
            from PerformanceSchedule s
            where s.status <> :cancelledStatus
              and s.startAt >= :from and s.startAt < :to
              and not exists (select 1 from ScheduleSeat ss where ss.schedule = s)
            """)
    long countWithoutSeats(@Param("from") LocalDateTime from,
                           @Param("to") LocalDateTime to,
                           @Param("cancelledStatus") String cancelledStatus);
}