package kr.co.ticketon.booking.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.co.ticketon.booking.entity.Booking;
import kr.co.ticketon.booking.entity.BookingSeat;
import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.booking.repository.BookingRepository;
import kr.co.ticketon.booking.repository.BookingSeatRepository;
import kr.co.ticketon.seat.entity.ScheduleSeat;
import kr.co.ticketon.seat.entity.ScheduleSeatStatus;
import kr.co.ticketon.seat.repository.ScheduleSeatRepository;
import kr.co.ticketon.payment.service.PaymentService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class BookingExpirationService {

    private final BookingRepository bookingRepository;
    private final BookingSeatRepository bookingSeatRepository;
    private final ScheduleSeatRepository scheduleSeatRepository;

    private static final int HOLD_CLEANUP_BATCH = 200;
    private final PaymentService paymentService;   // @RequiredArgsConstructor 가 주입
    /**
     * 30초마다 결제 기한이 지난 예매를 만료 처리한다.
     */
    @Scheduled(fixedDelay = 30_000)
    @Transactional
    public void expirePendingBookings() {

        LocalDateTime now = LocalDateTime.now();

        // 1) 결제 기한이 지난 PENDING 예매 먼저 처리
        List<Booking> expiredBookings =
                bookingRepository.findExpiredBookingsWithLock(BookingStatus.PENDING, now);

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

            paymentService.cancelBeforePay(booking.getBookingId());   // booking.expire() 바로 앞에 추가
            booking.expire();
            expiredCount++;
        }

        if (expiredCount > 0) {
            log.info("결제 기한 만료 예매 {}건 처리 완료", expiredCount);
        }

        // 2) 예매 없이 선점만 남은 만료 좌석 해제
        List<ScheduleSeat> expiredHolds = scheduleSeatRepository.findExpiredHoldsWithLock(
                ScheduleSeatStatus.HELD, now, Limit.of(HOLD_CLEANUP_BATCH));
        for (ScheduleSeat seat : expiredHolds) {
            seat.releaseHold();
        }
        if (!expiredHolds.isEmpty()) {
            log.info("만료된 임시 선점 좌석 {}건 해제", expiredHolds.size());
        }
    }
}