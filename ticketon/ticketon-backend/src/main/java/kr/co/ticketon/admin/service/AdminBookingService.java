package kr.co.ticketon.admin.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.co.ticketon.admin.dto.AdminBookingDetailResponse;
import kr.co.ticketon.admin.dto.AdminBookingDetailResponse.SeatItem;
import kr.co.ticketon.admin.dto.AdminBookingListResponse;
import kr.co.ticketon.admin.dto.AdminCountRow;
import kr.co.ticketon.admin.repository.AdminBookingRepository;
import kr.co.ticketon.admin.repository.AdminBookingSeatRepository;
import kr.co.ticketon.admin.repository.AdminPaymentRepository;
import kr.co.ticketon.admin.repository.AdminScheduleRepository;
import kr.co.ticketon.booking.entity.Booking;
import kr.co.ticketon.booking.entity.BookingSeat;
import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.payment.entity.Payment;
import kr.co.ticketon.payment.entity.PaymentStatus;
import kr.co.ticketon.schedule.entity.PerformanceSchedule;
import kr.co.ticketon.seat.entity.VenueSeat;
import kr.co.ticketon.ticket.entity.Ticket;
import kr.co.ticketon.ticket.repository.TicketRepository;
import kr.co.ticketon.admin.dto.AdminBookingExportRow;

import lombok.RequiredArgsConstructor;

/*
 * 관리자 예매·결제 조회 (목록·상세·CSV).
 * 예매·좌석·결제·티켓은 다른 팀원 도메인 → 여기서는 조회만 한다.
 * 관리자 취소·환불은 AdminBookingCancelService, 보상 포인트는 AdminBookingCompensationService 에 있다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminBookingService {

    private final AdminBookingRepository bookingRepository;
    private final AdminBookingSeatRepository bookingSeatRepository;
    private final AdminScheduleRepository scheduleRepository;
    private final AdminPaymentRepository paymentRepository;
    private final TicketRepository ticketRepository;   // 연승혁 님 Repository (조회만)

    // ===================== 목록 =====================

    public Page<AdminBookingListResponse> getBookings(BookingStatus status, PaymentStatus paymentStatus,
                                                      LocalDate from, LocalDate to, String keyword,
                                                      Long memberId, int page, int size) {
        // 시작일이 종료일보다 늦게 들어오면 서로 바꿔서 검색
        if (from != null && to != null && from.isAfter(to)) {
            LocalDate temp = from;
            from = to;
            to = temp;
        }

        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "bookingId"));
        Page<Booking> bookings = bookingRepository.search(
                status,
                paymentStatus,
                from != null ? from.atStartOfDay() : null,
                to != null ? to.plusDays(1).atStartOfDay() : null,   // 종료일 하루 전체 포함
                keyword == null ? "" : keyword.trim(),memberId,
                pageable);

        List<Long> bookingIds = bookings.map(Booking::getBookingId).getContent();
        if (bookingIds.isEmpty()) {
            return bookings.map(b -> AdminBookingListResponse.of(b, null, 0, null));
        }

        // 이 페이지에 필요한 회차·좌석 수·결제를 각각 쿼리 1번씩으로 모은다 (N+1 방지)
        Map<Long, PerformanceSchedule> schedules = findSchedules(
                bookings.stream().map(Booking::getScheduleId).collect(Collectors.toSet()));
        Map<Long, Long> seatCounts = bookingSeatRepository.countByBookingIds(bookingIds).stream()
                .collect(Collectors.toMap(AdminCountRow::id, AdminCountRow::count));
        Map<Long, Payment> payments = latestPayments(bookingIds);

        return bookings.map(b -> AdminBookingListResponse.of(
                b,
                schedules.get(b.getScheduleId()),
                seatCounts.getOrDefault(b.getBookingId(), 0L),
                payments.get(b.getBookingId())));
    }

    // ===================== CSV 다운로드용 =====================

    /* 한 번에 내려받을 수 있는 최대 건수 (넘으면 기간을 줄이도록 안내) */
    public static final int EXPORT_MAX_ROWS = 10_000;

    /*
     * 목록과 같은 검색 조건으로 전체(페이지 없이) 조회 → CSV 한 줄씩.
     * 회차·좌석 수·결제는 목록과 같은 방식으로 쿼리 1번씩 모아 온다 (N+1 방지)
     */
    public List<AdminBookingExportRow> getBookingsForExport(BookingStatus status, PaymentStatus paymentStatus,
                                                            LocalDate from, LocalDate to, String keyword,
                                                            Long memberId) {
        if (from != null && to != null && from.isAfter(to)) {
            LocalDate temp = from;
            from = to;
            to = temp;
        }

        Page<Booking> bookings = bookingRepository.search(
                status,
                paymentStatus,
                from != null ? from.atStartOfDay() : null,
                to != null ? to.plusDays(1).atStartOfDay() : null,
                keyword == null ? "" : keyword.trim(),memberId,
                PageRequest.of(0, EXPORT_MAX_ROWS, Sort.by(Sort.Direction.DESC, "bookingId")));

        if (bookings.getTotalElements() > EXPORT_MAX_ROWS) {
            throw BusinessException.withArgs(ErrorCode.EXPORT_TOO_LARGE, EXPORT_MAX_ROWS);
        }

        List<Booking> list = bookings.getContent();
        if (list.isEmpty()) {
            return List.of();
        }
        List<Long> bookingIds = list.stream().map(Booking::getBookingId).toList();
        Map<Long, PerformanceSchedule> schedules = findSchedules(
                list.stream().map(Booking::getScheduleId).collect(Collectors.toSet()));
        Map<Long, Long> seatCounts = bookingSeatRepository.countByBookingIds(bookingIds).stream()
                .collect(Collectors.toMap(AdminCountRow::id, AdminCountRow::count));
        Map<Long, Payment> payments = latestPayments(bookingIds);

        return list.stream()
                .map(b -> AdminBookingExportRow.of(
                        b,
                        schedules.get(b.getScheduleId()),
                        seatCounts.getOrDefault(b.getBookingId(), 0L),
                        payments.get(b.getBookingId())))
                .toList();
    }

    // ===================== 상세 =====================

    public AdminBookingDetailResponse getBooking(Long bookingId) {
        Booking booking = bookingRepository.findDetailById(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));

        PerformanceSchedule schedule = findSchedules(Set.of(booking.getScheduleId())).get(booking.getScheduleId());
        List<BookingSeat> bookingSeats = bookingSeatRepository.findWithSeatByBookingId(bookingId);

        // 좌석별 티켓 (티켓은 bookingSeatId 값으로 연결)
        Map<Long, Ticket> tickets = bookingSeats.isEmpty()
                ? Map.of()
                : ticketRepository.findByBookingSeatIdIn(
                        bookingSeats.stream().map(BookingSeat::getBookingSeatId).toList())
                .stream()
                .collect(Collectors.toMap(Ticket::getBookingSeatId, Function.identity()));

        List<SeatItem> seats = bookingSeats.stream()
                .map(bs -> toSeatItem(bs, tickets.get(bs.getBookingSeatId())))
                .toList();

        Payment payment = latestPayments(List.of(bookingId)).get(bookingId);
        return AdminBookingDetailResponse.of(booking, schedule, seats, payment);
    }

    // ===================== 내부 메서드 =====================

    private Map<Long, PerformanceSchedule> findSchedules(Set<Long> scheduleIds) {
        return scheduleRepository.findWithPerformanceByIdIn(scheduleIds).stream()
                .collect(Collectors.toMap(PerformanceSchedule::getScheduleId, Function.identity()));
    }

    /* 예매별 가장 최근 결제 (id 오름차순으로 받아서 같은 예매면 뒤의 것으로 덮어씀) */
    private Map<Long, Payment> latestPayments(List<Long> bookingIds) {
        return paymentRepository.findByBookingIdInOrderByIdAsc(bookingIds).stream()
                .collect(Collectors.toMap(Payment::getBookingId, Function.identity(), (older, newer) -> newer));
    }

    private SeatItem toSeatItem(BookingSeat bs, Ticket ticket) {
        VenueSeat venueSeat = bs.getScheduleSeat().getVenueSeat();
        return new SeatItem(
                bs.getBookingSeatId(),
                bs.getScheduleSeat().getScheduleSeatId(),   // 배치도 강조용 회차 좌석 ID
                bs.getScheduleSeat().getSeatGrade(),        // 좌석 등급은 회차 좌석(schedule_seat) 기준
                venueSeat.getSection(),
                venueSeat.getRowLabel(),
                venueSeat.getSeatNumber(),
                bs.getSeatPrice(),
                ticket != null ? ticket.getTicketNumber() : null,
                ticket != null ? ticket.getStatus() : null);
    }
}