package kr.co.ticketon.booking.service;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Optional;

import kr.co.ticketon.booking.repository.BookingRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.booking.repository.BookingSeatRepository;
import kr.co.ticketon.seat.port.PendingBookingChecker;

@Component
public class BookingPendingChecker implements PendingBookingChecker {

    private final BookingSeatRepository bookingSeatRepository;
    private final BookingRepository bookingRepository;

    public BookingPendingChecker(BookingSeatRepository bookingSeatRepository,
                                 BookingRepository bookingRepository) {
        this.bookingSeatRepository = bookingSeatRepository;
        this.bookingRepository = bookingRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasPendingBooking(Collection<Long> scheduleSeatIds) {
        return bookingSeatRepository
                .existsByScheduleSeat_ScheduleSeatIdInAndBooking_Status(
                        scheduleSeatIds, BookingStatus.PENDING);
    }

    @Override
    public Optional<Long> findActivePendingBookingId(Long memberId, Long scheduleId) {
        return bookingRepository
                .findActivePendingIds(memberId, scheduleId, BookingStatus.PENDING, LocalDateTime.now())
                .stream().findFirst();
    }
}
