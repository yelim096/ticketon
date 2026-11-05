package kr.co.ticketon.admin.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import kr.co.ticketon.admin.dto.AdminTicketCheckRow;
import kr.co.ticketon.admin.dto.AdminTodayEntryResponse;
import kr.co.ticketon.ticket.entity.Ticket;
import kr.co.ticketon.ticket.entity.TicketStatus;

/*
 * 관리자 검표(입장 확인)용 티켓 조회 Repository.
 * Ticket 엔티티는 연승혁 님 것 → 여기서는 조회·잠금만 하고, 입장 처리 자체는 TicketService.useByQr 를 쓴다.
 *
 * Ticket 에는 BookingSeat 연관관계가 없고 bookingSeatId(Long) 값만 있어서
 * "join BookingSeat bs on bs.bookingSeatId = t.bookingSeatId" 처럼 엔티티 조인(on 조건)으로 잇는다.
 * 좌석 등급은 booking_seat 이 아니라 schedule_seat 에서 읽는다 (로컬·통합 DB 모두 있는 컬럼)
 */
public interface AdminTicketRepository extends JpaRepository<Ticket, Long> {

    String CHECK_SELECT = """
            select new kr.co.ticketon.admin.dto.AdminTicketCheckRow(
                t.id, t.ticketNumber, t.status, t.usedAt,
                b.bookingId, b.bookingNumber, b.status,
                m.loginId, m.nickname,
                p.prfnm, ps.scheduleId, ps.startAt, ps.status, v.fcltynm,
                vs.floor, vs.section, vs.rowLabel, vs.seatNumber, ss.seatGrade, vs.wheelchair)
            from Ticket t
            join BookingSeat bs on bs.bookingSeatId = t.bookingSeatId
            join bs.booking b
            join b.member m
            join bs.scheduleSeat ss
            join ss.venueSeat vs
            join ss.schedule ps
            join ps.performance p
            join ps.venue v
            """;

    /* QR 값 또는 티켓 번호로 찾기 (QR 이 안 찍히면 티켓 번호를 직접 입력) */
    @Query(CHECK_SELECT + " where t.qrToken = :code or t.ticketNumber = :code")
    Optional<AdminTicketCheckRow> findCheckRowByCode(@Param("code") String code);

    /* 티켓 ID로 찾기 (입장 처리 직후 바뀐 상태를 다시 읽을 때) */
    @Query(CHECK_SELECT + " where t.id = :ticketId")
    Optional<AdminTicketCheckRow> findCheckRowById(@Param("ticketId") Long ticketId);

    /*
     * 회차별 티켓 명단 (오늘 입장 현황에서 회차를 펼칠 때). 취소된 티켓은 뺀다.
     * 검표 조회와 같은 CHECK_SELECT 를 써서 한 줄 모양(AdminTicketCheckRow)이 같다 → 응답 DTO 도 그대로 재사용
     * 좌석 순서는 공연장 좌석 등록 순서(venue_seat_id) = 배치도 순서
     */
    @Query(CHECK_SELECT + """
             where ps.scheduleId = :scheduleId
               and t.status <> :cancelled
             order by vs.venueSeatId
            """)
    List<AdminTicketCheckRow> findScheduleTicketRows(@Param("scheduleId") Long scheduleId,
                                                     @Param("cancelled") TicketStatus cancelled);

    /*
     * 입장 처리 전에 티켓을 잠근다.
     * 입구 두 곳에서 같은 QR 을 거의 동시에 찍어도 한 쪽만 입장 처리되고, 다른 쪽은 "이미 입장" 으로 막힌다
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Ticket t where t.id = :ticketId")
    Optional<Ticket> findByIdForUpdate(@Param("ticketId") Long ticketId);

    /*
     * 오늘 회차별 입장 현황 (취소된 티켓 제외).
     * count(case ... then 1 end) : 조건에 맞지 않으면 null → count 에서 빠진다 = 입장한 티켓 수
     */
    @Query("""
            select new kr.co.ticketon.admin.dto.AdminTodayEntryResponse(
                ps.scheduleId, p.prfnm, v.fcltynm, ps.startAt,
                count(case when t.status = :used then 1 end),
                count(t))
            from Ticket t
            join BookingSeat bs on bs.bookingSeatId = t.bookingSeatId
            join bs.scheduleSeat ss
            join ss.schedule ps
            join ps.performance p
            join ps.venue v
            where ps.startAt >= :start and ps.startAt < :end
              and t.status <> :cancelled
            group by ps.scheduleId, p.prfnm, v.fcltynm, ps.startAt
            order by ps.startAt, ps.scheduleId
            """)
    List<AdminTodayEntryResponse> findTodayEntries(@Param("start") LocalDateTime start,
                                                   @Param("end") LocalDateTime end,
                                                   @Param("used") TicketStatus used,
                                                   @Param("cancelled") TicketStatus cancelled);
}