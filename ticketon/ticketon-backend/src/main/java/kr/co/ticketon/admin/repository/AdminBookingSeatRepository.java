package kr.co.ticketon.admin.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import kr.co.ticketon.admin.dto.AdminCountRow;
import kr.co.ticketon.booking.entity.BookingSeat;

/*
 * 관리자 전용 예매 좌석 조회 Repository.
 */
public interface AdminBookingSeatRepository extends JpaRepository<BookingSeat, Long> {

    /* 예매별 좌석 수 (목록 화면, 쿼리 1번) */
    @Query("""
            select new kr.co.ticketon.admin.dto.AdminCountRow(bs.booking.bookingId, count(bs))
            from BookingSeat bs
            where bs.booking.bookingId in :bookingIds
            group by bs.booking.bookingId
            """)
    List<AdminCountRow> countByBookingIds(@Param("bookingIds") List<Long> bookingIds);

    /* 예매 하나의 좌석 + 회차 좌석 + 공연장 좌석(구역·열·번호)을 한 번에 */
    @Query("""
            select bs
            from BookingSeat bs
            join fetch bs.scheduleSeat ss
            join fetch ss.venueSeat
            where bs.booking.bookingId = :bookingId
            order by bs.bookingSeatId
            """)
    List<BookingSeat> findWithSeatByBookingId(@Param("bookingId") Long bookingId);

    /* 예매의 좌석 ID 목록 (관리자 취소: 티켓 USED 확인용) */
    @Query("""
            select bs.bookingSeatId
            from BookingSeat bs
            where bs.booking.bookingId = :bookingId
            """)
    List<Long> findBookingSeatIdsByBookingId(@Param("bookingId") Long bookingId);

    /*
     * 예매의 회차 좌석 ID 목록 (관리자 취소: 좌석 잠금용).
     * 엔티티가 아니라 ID 값만 가져와야 이후 잠금 조회에서 최신 좌석 상태를 읽는다
     */
    @Query("""
            select bs.scheduleSeat.scheduleSeatId
            from BookingSeat bs
            where bs.booking.bookingId = :bookingId
            order by bs.scheduleSeat.scheduleSeatId
            """)
    List<Long> findScheduleSeatIdsByBookingId(@Param("bookingId") Long bookingId);
}