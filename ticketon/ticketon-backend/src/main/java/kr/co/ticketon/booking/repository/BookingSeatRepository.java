package kr.co.ticketon.booking.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import kr.co.ticketon.booking.entity.BookingSeat;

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
}
