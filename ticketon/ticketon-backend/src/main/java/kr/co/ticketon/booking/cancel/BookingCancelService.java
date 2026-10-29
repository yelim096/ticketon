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
import kr.co.ticketon.payment.service.PaymentService;
import kr.co.ticketon.seat.entity.ScheduleSeat;
import kr.co.ticketon.seat.repository.ScheduleSeatRepository;

@Service
public class BookingCancelService {

    private final BookingRepository bookingRepository;
    private final BookingSeatRepository bookingSeatRepository;
    private final ScheduleSeatRepository scheduleSeatRepository;
    private final PaymentService paymentService;

    public BookingCancelService(
            BookingRepository bookingRepository,
            BookingSeatRepository bookingSeatRepository,
            ScheduleSeatRepository scheduleSeatRepository,
            PaymentService paymentService
    ) {
        this.bookingRepository = bookingRepository;
        this.bookingSeatRepository = bookingSeatRepository;
        this.scheduleSeatRepository = scheduleSeatRepository;
        this.paymentService = paymentService;
    }

    /** 회원 본인의 결제 대기 예매를 취소하거나, 확정 예매를 PG 환불 후 취소한다. */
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

        boolean pending = booking.getStatus() == BookingStatus.PENDING;
        boolean confirmed = booking.getStatus() == BookingStatus.CONFIRMED;
        if (!pending && !confirmed) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "취소할 수 있는 예매 상태가 아닙니다."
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
                if (pending) {
                    seat.releaseHoldByMember(memberId);
                } else {
                    seat.releaseBookedSeat();
                }
            }
        }

        if (confirmed) {
            BigDecimal cancelFee = booking.getCancelFee() == null ? BigDecimal.ZERO : booking.getCancelFee();
            paymentService.refund(bookingId, cancelFee,
                    reason == null || reason.isBlank() ? "예매 취소" : reason);
            booking.cancel("MEMBER", cancelFee);
            return BookingResponse.from(booking);
        }

        paymentService.cancelBeforePay(bookingId);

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

    /** 좌석 재선택을 위해, 해당 좌석이 속한 내 결제 대기 예매를 취소한다. */
    @Transactional
    public void cancelMyPendingBySeats(List<Long> scheduleSeatIds, Long memberId) {
        if (scheduleSeatIds == null || scheduleSeatIds.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "좌석 정보가 없습니다.");
        }
        List<Long> bookingIds = bookingSeatRepository.findPendingBookingIds(
                memberId, BookingStatus.PENDING, scheduleSeatIds);
        for (Long bookingId : bookingIds) {
            cancelMyBooking(bookingId, memberId, "좌석 재선택");
        }
    }
}
