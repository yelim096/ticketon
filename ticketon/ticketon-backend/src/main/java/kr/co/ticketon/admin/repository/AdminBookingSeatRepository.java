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
}