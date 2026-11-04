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
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.ticket.entity.TicketStatus;
import kr.co.ticketon.ticket.repository.TicketRepository;
import kr.co.ticketon.seat.entity.ScheduleSeat;
import kr.co.ticketon.seat.repository.ScheduleSeatRepository;

@Service
public class BookingCancelService {

    private final BookingRepository bookingRepository;
    private final BookingSeatRepository bookingSeatRepository;
    private final ScheduleSeatRepository scheduleSeatRepository;
    private final PaymentService paymentService;
    private final BookingCancellationPolicy cancellationPolicy;
    private final TicketRepository ticketRepository;

    public BookingCancelService(
            BookingRepository bookingRepository,
            BookingSeatRepository bookingSeatRepository,
            ScheduleSeatRepository scheduleSeatRepository,
            PaymentService paymentService,
            BookingCancellationPolicy cancellationPolicy,
            TicketRepository ticketRepository
    ) {
        this.bookingRepository = bookingRepository;
        this.bookingSeatRepository = bookingSeatRepository;
        this.scheduleSeatRepository = scheduleSeatRepository;
        this.paymentService = paymentService;
        this.cancellationPolicy = cancellationPolicy;
        this.ticketRepository = ticketRepository;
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
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND)
                );

        boolean pending = booking.getStatus() == BookingStatus.PENDING;
        boolean confirmed = booking.getStatus() == BookingStatus.CONFIRMED;
        if (!pending && !confirmed) {
            throw new BusinessException(ErrorCode.BOOKING_CANCEL_NOT_ALLOWED);
        }

        // 결제가 완료된 예매의 취소·환불은 공연 당일부터 막는다.
        if (confirmed) {
            cancellationPolicy.requireNotPerformanceDate(booking.getScheduleId());
        }

        List<BookingSeat> bookingSeats =
                bookingSeatRepository.findAllByBooking_BookingId(bookingId);

        List<Long> scheduleSeatIds = bookingSeats.stream()
                .map(seat -> seat.getScheduleSeat().getScheduleSeatId())
                .distinct()
                .sorted()
                .collect(Collectors.toList());

        // Ticket rows are locked before the external PG call. QR entry uses the same row lock,
        // so a ticket cannot become USED between this check and the refund.
        if (confirmed && !bookingSeats.isEmpty()) {
            boolean hasUsedTicket = ticketRepository.findByBookingSeatIdInForUpdate(
                            bookingSeats.stream().map(BookingSeat::getBookingSeatId).toList())
                    .stream().anyMatch(ticket -> ticket.getStatus() == TicketStatus.USED);
            if (hasUsedTicket) {
                throw new BusinessException(ErrorCode.TICKET_ALREADY_USED);
            }
        }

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
            BigDecimal cancelFee =
                    cancellationPolicy.calculateCancelFee(booking.getScheduleId(), booking.getFinalAmount());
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

    /** 같은 좌석의 권종을 바꿔 다시 예매할 때: 좌석 선점은 그대로 두고 기존 결제 대기 예매만 취소한다. */
    @Transactional
    public void cancelPendingKeepingHolds(Long bookingId, Long memberId) {
        Booking booking = bookingRepository
                .findByBookingIdAndMemberIdWithLock(bookingId, memberId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "예매 내역을 찾을 수 없습니다."));

        if (booking.getStatus() != BookingStatus.PENDING) {
            return;
        }

        paymentService.cancelBeforePay(bookingId);

        boolean paymentExpired = booking.getPaymentDueAt() != null
                && !booking.getPaymentDueAt().isAfter(LocalDateTime.now());
        if (paymentExpired) {
            booking.expire();
        } else {
            booking.cancel("MEMBER", BigDecimal.ZERO);
        }
    }
}
