package kr.co.ticketon.booking.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.co.ticketon.booking.entity.Booking;
import kr.co.ticketon.booking.entity.BookingSeat;
import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.booking.repository.BookingRepository;
import kr.co.ticketon.booking.repository.BookingSeatRepository;
import kr.co.ticketon.seat.entity.ScheduleSeat;
import kr.co.ticketon.seat.repository.ScheduleSeatRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class BookingExpirationService {

    private final BookingRepository bookingRepository;
    private final BookingSeatRepository bookingSeatRepository;
    private final ScheduleSeatRepository scheduleSeatRepository;

    /**
     * 30초마다 결제 기한이 지난 예매를 만료 처리한다.
     */
    @Scheduled(fixedDelay = 30_000)
    @Transactional
    public void expirePendingBookings() {
        LocalDateTime now = LocalDateTime.now();

        List<Booking> expiredBookings =
                bookingRepository.findExpiredBookingsWithLock(
                        BookingStatus.PENDING,
                        now
                );

        if (expiredBookings.isEmpty()) {
            return;
        }

        int expiredCount = 0;

        for (Booking booking : expiredBookings) {
            // 조회 이후에도 결제 대기 상태인지 재확인한다.
            if (booking.getStatus() != BookingStatus.PENDING) {
                continue;
            }

            if (booking.getPaymentDueAt() == null
                    || booking.getPaymentDueAt().isAfter(now)) {
                continue;
            }

            List<BookingSeat> bookingSeats =
                    bookingSeatRepository.findAllByBooking_BookingId(
                            booking.getBookingId()
                    );

            List<Long> scheduleSeatIds = bookingSeats.stream()
                    .map(bookingSeat ->
                            bookingSeat.getScheduleSeat().getScheduleSeatId()
                    )
                    .distinct()
                    .sorted()
                    .collect(Collectors.toList());

            // 좌석이 존재하면 잠금을 획득한 뒤 조건에 맞는 좌석만 해제한다.
            if (!scheduleSeatIds.isEmpty()) {
                List<ScheduleSeat> scheduleSeats =
                        scheduleSeatRepository.findAllByIdsWithLock(
                                scheduleSeatIds
                        );

                Long memberId = booking.getMember().getId();

                for (ScheduleSeat seat : scheduleSeats) {
                    seat.releaseHoldIfExpired(memberId, now);
                }
            }

            booking.expire();
            expiredCount++;
        }

        if (expiredCount > 0) {
            log.info("결제 기한 만료 예매 {}건 처리 완료", expiredCount);
        }
    }
}