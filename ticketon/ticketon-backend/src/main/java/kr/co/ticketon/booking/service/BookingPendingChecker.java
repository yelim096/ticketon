package kr.co.ticketon.booking.service;

import java.util.Collection;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.booking.repository.BookingSeatRepository;
import kr.co.ticketon.seat.port.PendingBookingChecker;

@Component
public class BookingPendingChecker implements PendingBookingChecker {

    private final BookingSeatRepository bookingSeatRepository;

    public BookingPendingChecker(BookingSeatRepository bookingSeatRepository) {
        this.bookingSeatRepository = bookingSeatRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasPendingBooking(Collection<Long> scheduleSeatIds) {
        return bookingSeatRepository
                .existsByScheduleSeat_ScheduleSeatIdInAndBooking_Status(
                        scheduleSeatIds, BookingStatus.PENDING);
    }
}
