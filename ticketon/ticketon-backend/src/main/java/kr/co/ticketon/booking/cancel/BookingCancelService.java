package kr.co.ticketon.booking.cancel;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import kr.co.ticketon.booking.dto.BookingResponse;
import kr.co.ticketon.booking.entity.Booking;
import kr.co.ticketon.booking.entity.BookingSeat;
import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.booking.repository.BookingRepository;
import kr.co.ticketon.booking.repository.BookingSeatRepository;
import kr.co.ticketon.seat.entity.ScheduleSeat;
import kr.co.ticketon.seat.repository.ScheduleSeatRepository;

@Service
public class BookingCancelService {

    private final BookingRepository bookingRepository;
    private final BookingSeatRepository bookingSeatRepository;
    private final ScheduleSeatRepository scheduleSeatRepository;

    public BookingCancelService(
            BookingRepository bookingRepository,
            BookingSeatRepository bookingSeatRepository,
            ScheduleSeatRepository scheduleSeatRepository
    ) {
        this.bookingRepository = bookingRepository;
        this.bookingSeatRepository = bookingSeatRepository;
        this.scheduleSeatRepository = scheduleSeatRepository;
    }

    /**
     * 회원 본인의 결제 대기 예매를 취소한다.
     */
    @Transactional
    public BookingResponse cancelMyBooking(
            Long bookingId,
            Long memberId,
            String reason
    ) {
        if (bookingId == null || bookingId <= 0
                || memberId == null || memberId <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "예매 ID가 올바르지 않습니다."
            );
        }

        // 본인 예매를 잠금 조회한다.
        Booking booking = bookingRepository
                .findByBookingIdAndMemberIdWithLock(bookingId, memberId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "예매 내역을 찾을 수 없습니다."
                ));

        // 결제 대기 상태만 취소할 수 있다.
        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "결제 대기 상태의 예매만 취소할 수 있습니다."
            );
        }

        List<BookingSeat> bookingSeats =
                bookingSeatRepository.findAllByBooking_BookingId(bookingId);

        List<Long> scheduleSeatIds = bookingSeats.stream()
                .map(seat -> seat.getScheduleSeat().getScheduleSeatId())
                .distinct()
                .sorted()
                .collect(Collectors.toList());

        // 결제 기한을 확인한다.
        LocalDateTime now = LocalDateTime.now();
        boolean paymentExpired =
                booking.getPaymentDueAt() != null
                        && !booking.getPaymentDueAt().isAfter(now);

        // 관련 좌석을 잠근 후 본인 소유의 임시 선점만 해제한다.
        if (!scheduleSeatIds.isEmpty()) {
            List<ScheduleSeat> scheduleSeats =
                    scheduleSeatRepository.findAllByIdsWithLock(scheduleSeatIds);

            if (scheduleSeats.size() != scheduleSeatIds.size()) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "예매 좌석 정보를 확인할 수 없습니다."
                );
            }

            for (ScheduleSeat seat : scheduleSeats) {
                seat.releaseHoldByMember(memberId);
            }
        }

        if (paymentExpired) {
            // 결제 기한이 지난 예매는 만료 처리한다.
            booking.expire();
        } else {
            // 결제 기한이 남은 경우 회원 취소로 처리한다.
            // 기존 로직과 동일하게 환불 금액은 0원이다.
            booking.cancel("MEMBER", BigDecimal.ZERO);
        }

        return BookingResponse.from(booking);
    }
}