package kr.co.ticketon.booking.repository;

import java.util.Collection;
import java.util.List;

import kr.co.ticketon.booking.entity.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import kr.co.ticketon.booking.entity.BookingSeat;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingSeatRepository
        extends JpaRepository<BookingSeat, Long> {

    // 특정 예매에 포함된 좌석 조회
    List<BookingSeat> findAllByBooking_BookingId(Long bookingId);

    // 특정 회차 좌석의 예매 이력 조회
    List<BookingSeat> findAllByScheduleSeat_ScheduleSeatId(
            Long scheduleSeatId
    );

    // 예매에 포함된 좌석 수 조회
    long countByBooking_BookingId(Long bookingId);

    // 특정 예매에서 해당 회차 좌석이 포함되어 있는지 확인
    boolean existsByBooking_BookingIdAndScheduleSeat_ScheduleSeatId(
            Long bookingId,
            Long scheduleSeatId
    );

    boolean existsByScheduleSeat_ScheduleSeatIdInAndBooking_Status(
            Collection<Long> scheduleSeatIds, BookingStatus status);

    @Query("""
        SELECT bs FROM BookingSeat bs
        JOIN FETCH bs.booking b
        JOIN FETCH bs.scheduleSeat ss
        WHERE b.member.id = :memberId
          AND b.status = :status
          AND ss.scheduleSeatId IN :scheduleSeatIds
        """)
    List<BookingSeat> findByMemberAndStatusAndSeatIds(
            @Param("memberId") Long memberId,
            @Param("status") BookingStatus status,
            @Param("scheduleSeatIds") Collection<Long> scheduleSeatIds);

    @Query("""
        select distinct bs.booking.bookingId
        from BookingSeat bs
        where bs.booking.member.id = :memberId
          and bs.booking.status = :status
          and bs.scheduleSeat.scheduleSeatId in :ids
        """)
    List<Long> findPendingBookingIds(@Param("memberId") Long memberId,
                                     @Param("status") BookingStatus status,
                                     @Param("ids") Collection<Long> ids);
}
