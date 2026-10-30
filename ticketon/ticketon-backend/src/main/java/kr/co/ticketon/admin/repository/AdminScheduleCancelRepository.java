package kr.co.ticketon.admin.repository;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import kr.co.ticketon.booking.entity.Booking;
import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.payment.entity.PaymentStatus;
import kr.co.ticketon.ticket.entity.TicketStatus;

/*
 * 예매가 있는 회차 취소(일괄 환불)용 조회.
 * Booking·Payment·Ticket 엔티티는 박지민 님·연승혁 님 것 → 조회·잠금만 한다.
 */
public interface AdminScheduleCancelRepository extends JpaRepository<Booking, Long> {

    /* 회차의 특정 상태 예매 ID (환불 대상 = CONFIRMED) */
    @Query("""
            select b.bookingId
            from Booking b
            where b.scheduleId = :scheduleId
              and b.status = :status
            order by b.bookingId
            """)
    List<Long> findIdsByScheduleAndStatus(@Param("scheduleId") Long scheduleId,
                                          @Param("status") BookingStatus status);

    /* 회차의 결제 대기 예매를 잠그고 조회 (회원이 같은 순간 결제 승인하는 것과 겹치지 않게) */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select b
            from Booking b
            where b.scheduleId = :scheduleId
              and b.status = :status
            """)
    List<Booking> findByScheduleAndStatusForUpdate(@Param("scheduleId") Long scheduleId,
                                                   @Param("status") BookingStatus status);

    /* 회차 상태별 예매 수 */
    @Query("""
            select count(b)
            from Booking b
            where b.scheduleId = :scheduleId
              and b.status = :status
            """)
    long countByScheduleAndStatus(@Param("scheduleId") Long scheduleId,
                                  @Param("status") BookingStatus status);

    /* 확정 예매의 결제 완료 금액 합계 (환불 예정 금액) */
    @Query("""
            select coalesce(sum(p.amount), 0)
            from Payment p
            where p.status = :paid
              and p.bookingId in (select b.bookingId from Booking b
                                  where b.scheduleId = :scheduleId and b.status = :confirmed)
            """)
    BigDecimal sumPaidAmount(@Param("scheduleId") Long scheduleId,
                             @Param("confirmed") BookingStatus confirmed,
                             @Param("paid") PaymentStatus paid);

    /* 확정 예매 중 이미 입장한(USED) 티켓이 있는 예매 수 → 환불 불가로 남는다 */
    @Query("""
            select count(distinct bs.booking.bookingId)
            from Ticket t
            join BookingSeat bs on bs.bookingSeatId = t.bookingSeatId
            where bs.booking.scheduleId = :scheduleId
              and bs.booking.status = :confirmed
              and t.status = :used
            """)
    long countBookingsWithUsedTicket(@Param("scheduleId") Long scheduleId,
                                     @Param("confirmed") BookingStatus confirmed,
                                     @Param("used") TicketStatus used);
}