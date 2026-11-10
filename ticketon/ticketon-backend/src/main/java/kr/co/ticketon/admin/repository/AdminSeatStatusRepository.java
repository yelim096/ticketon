package kr.co.ticketon.admin.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import kr.co.ticketon.admin.dto.AdminSeatStatusRow;
import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.seat.entity.ScheduleSeat;
import kr.co.ticketon.seat.entity.ScheduleSeatStatus;

/*
 * 관리자 회차 좌석 현황·판매 중지 Repository.
 * ScheduleSeat 엔티티(박지민 님)는 수정하지 않고, 조회와 "조건부 일괄 UPDATE"만 둔다.
 */
public interface AdminSeatStatusRepository extends JpaRepository<ScheduleSeat, Long> {

    /*
     * 회차 좌석 전체 + 좌석을 가진 예매 번호 (결제 대기·확정) + 판매 중지 사유 (관리자가 막은 좌석만).
     * 사유·관리자는 연관관계 없이 ID 값으로 left join (AdminSeatBlock·Member 엔티티를 고치지 않음)
     * 좌석 번호(venue_seat_id) 순 → 배치도가 없을 때도 열 순서가 유지된다
     */
    @Query("""
            select new kr.co.ticketon.admin.dto.AdminSeatStatusRow(
                ss.scheduleSeatId,
                vs.floor,
                vs.section,
                vs.rowLabel,
                vs.seatNumber,
                ss.seatGrade,
                ss.price,
                vs.wheelchair,
                ss.status,
                ss.holdExpiresAt,
                vs.posX,
                vs.posY,
                (select max(bs.booking.bookingId)
                   from BookingSeat bs
                  where bs.scheduleSeat = ss
                    and bs.booking.status in :activeStatuses),
                blk.reason,
                blocker.loginId,
                blk.blockedAt
            )
            from ScheduleSeat ss
            join ss.venueSeat vs
            left join AdminSeatBlock blk on blk.scheduleSeatId = ss.scheduleSeatId
            left join Member blocker on blocker.id = blk.blockedBy
            where ss.schedule.scheduleId = :scheduleId
            order by vs.venueSeatId
            """)
    List<AdminSeatStatusRow> findSeatStatus(
            @Param("scheduleId") Long scheduleId,
            @Param("activeStatuses") Collection<BookingStatus> activeStatuses
    );

    /*
     * 좌석 상태 바꾸기 (판매 중지: AVAILABLE → BLOCKED / 판매 재개: BLOCKED → AVAILABLE).
     *
     * - "지금 상태가 from 인 좌석만" 바꾼다. 회원 선점(SeatHoldService)은 좌석 행을 PESSIMISTIC_WRITE 로 잠그고,
     *   이 UPDATE 도 같은 행 잠금을 기다린 뒤 최신 상태로 조건을 다시 보므로
     *   "회원이 방금 선점한 좌석을 관리자가 막아 버리는" 일이 생기지 않는다 (그 좌석은 건너뜀 → skipped)
     * - 다른 회차 좌석 ID 가 섞여 와도 scheduleId 조건으로 걸러진다
     * - 취소된 회차면 바꾸지 않는다 (exists 조건). 서비스에서 먼저 검사하지만,
     *   검사 직후 다른 관리자가 회차를 취소해도 좌석이 다시 열리지 않게 UPDATE 안에서 한 번 더 본다
     * - 일괄 UPDATE 는 @Version 이 자동으로 오르지 않아서 직접 +1 (blockSeats 와 같은 방식)
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update ScheduleSeat ss
               set ss.status = :to,
                   ss.updatedAt = :now,
                   ss.version = ss.version + 1
             where ss.schedule.scheduleId = :scheduleId
               and ss.scheduleSeatId in :seatIds
               and ss.status = :from
               and exists (select 1 from PerformanceSchedule s
                            where s.scheduleId = :scheduleId
                              and s.status <> :cancelledStatus)
            """)
    int changeStatus(
            @Param("scheduleId") Long scheduleId,
            @Param("seatIds") Collection<Long> seatIds,
            @Param("from") ScheduleSeatStatus from,
            @Param("to") ScheduleSeatStatus to,
            @Param("cancelledStatus") String cancelledStatus,
            @Param("now") LocalDateTime now
    );
}