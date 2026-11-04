package kr.co.ticketon.booking.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

import kr.co.ticketon.booking.cancel.BookingCancelService;
import kr.co.ticketon.booking.dto.BookingDetailResponse;
import kr.co.ticketon.booking.dto.BookingResponse;
import kr.co.ticketon.booking.dto.BookingSeatResponse;
import kr.co.ticketon.booking.dto.CreateBookingRequest;
import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.seat.pricing.SeatPricing;
import kr.co.ticketon.seat.pricing.TicketType;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.EntityManager;
import kr.co.ticketon.booking.entity.Booking;
import kr.co.ticketon.booking.entity.BookingSeat;
import kr.co.ticketon.booking.repository.BookingRepository;
import kr.co.ticketon.booking.repository.BookingSeatRepository;
import kr.co.ticketon.member.entity.Member;
import kr.co.ticketon.seat.entity.ScheduleSeat;
import kr.co.ticketon.seat.entity.ScheduleSeatStatus;
import kr.co.ticketon.seat.repository.ScheduleSeatRepository;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;

@Service
public class BookingService {

    private static final int MAX_BOOKING_SEATS = 4;

    private final BookingRepository bookingRepository;
    private final BookingSeatRepository bookingSeatRepository;
    private final ScheduleSeatRepository scheduleSeatRepository;
    private final EntityManager entityManager;
    private final BookingCancelService bookingCancelService;

    public BookingService(
            BookingRepository bookingRepository,
            BookingSeatRepository bookingSeatRepository,
            ScheduleSeatRepository scheduleSeatRepository,
            EntityManager entityManager,
            BookingCancelService bookingCancelService
    ) {
        this.bookingRepository = bookingRepository;
        this.bookingSeatRepository = bookingSeatRepository;
        this.scheduleSeatRepository = scheduleSeatRepository;
        this.entityManager = entityManager;
        this.bookingCancelService = bookingCancelService;
    }

    /**
     * 임시 선점한 좌석으로 결제 대기 예매를 생성한다.
     *
     * 좌석 상태는 HELD로 유지하며, 실제 결제 성공 시
     * 별도의 결제 처리 로직에서 BOOKED로 변경한다.
     */
    @Transactional
    public Booking createPendingBooking(
            List<CreateBookingRequest.Item> items,
            Long memberId
    ) {
        List<Long> scheduleSeatIds = items == null ? null
                : items.stream().map(CreateBookingRequest.Item::scheduleSeatId).toList();
        validateRequest(scheduleSeatIds, memberId);

        LocalDateTime now = LocalDateTime.now();

        Set<Long> uniqueIds = new HashSet<>(scheduleSeatIds);
        if (uniqueIds.size() != scheduleSeatIds.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "동일한 좌석을 중복으로 선택할 수 없습니다.");
        }

        List<ScheduleSeat> seats = scheduleSeatRepository.findAllByIdsWithLock(scheduleSeatIds);
        if (seats.size() != scheduleSeatIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "요청한 좌석 중 존재하지 않는 좌석이 있습니다.");
        }

        for (ScheduleSeat seat : seats) {
            validateSeatHold(seat, memberId, now);
        }

        Long scheduleId = seats.get(0).getSchedule().getScheduleId();
        for (ScheduleSeat seat : seats) {
            if (!scheduleId.equals(seat.getSchedule().getScheduleId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "서로 다른 공연 회차의 좌석은 함께 예매할 수 없습니다.");
            }
        }

// 권종 확정: 휠체어석은 서버가 '장애인 및 국가유공자'로 고정한다.
        Map<Long, TicketType> requested = new LinkedHashMap<>();
        for (CreateBookingRequest.Item item : items) {
            requested.put(item.scheduleSeatId(), item.ticketType());
        }
        Map<Long, TicketType> resolved = new LinkedHashMap<>();
        for (ScheduleSeat seat : seats) {
            resolved.put(seat.getScheduleSeatId(),
                    SeatPricing.resolve(seat, requested.get(seat.getScheduleSeatId())));
        }

        // 같은 좌석이 이미 내 결제 대기 예매에 있으면
        //  - 권종이 완전히 같으면 기존 예매를 그대로 쓰고
        //  - 권종이 바뀌었으면 기존 예매를 취소한 뒤 새로 만든다 (좌석 선점은 유지)
        List<BookingSeat> pendingSeats = bookingSeatRepository
                .findByMemberAndStatusAndSeatIds(memberId, BookingStatus.PENDING, scheduleSeatIds);
        if (!pendingSeats.isEmpty()) {
            Set<Long> pendingBookingIds = pendingSeats.stream()
                    .map(bs -> bs.getBooking().getBookingId())
                    .collect(Collectors.toCollection(LinkedHashSet::new));

            if (pendingBookingIds.size() == 1) {
                Booking existing = pendingSeats.get(0).getBooking();
                List<BookingSeat> existingSeats =
                        bookingSeatRepository.findAllByBooking_BookingId(existing.getBookingId());

                Set<Long> existingSeatIds = existingSeats.stream()
                        .map(bs -> bs.getScheduleSeat().getScheduleSeatId())
                        .collect(Collectors.toSet());

                if (existingSeatIds.equals(new HashSet<>(scheduleSeatIds))) {
                    boolean sameTickets = existingSeats.stream().allMatch(bs ->
                            bs.getTicketType() == resolved.get(bs.getScheduleSeat().getScheduleSeatId()));
                    if (sameTickets) {
                        return existing;                                           // 권종까지 같으면 기존 예매 사용
                    }
                    bookingCancelService.cancelPendingKeepingHolds(                // 권종만 바뀜 → 취소 후 재생성
                            existing.getBookingId(), memberId);
                } else {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "결제 대기 중인 예매가 있습니다. 마이페이지에서 취소하거나 결제 대기 시간이 만료된 후 다시 선택해 주세요.");
                }
            } else {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "결제 대기 중인 예매가 있습니다. 마이페이지에서 취소하거나 결제 대기 시간이 만료된 후 다시 선택해 주세요.");
            }
        }

        // 위에서 정리하고도 이 회차에 다른 좌석으로 만든 유효한 결제 대기 예매가 남아 있으면 거절한다.
        List<Long> active = bookingRepository
                .findActivePendingIds(memberId, scheduleId, BookingStatus.PENDING, now);
        if (!active.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "PENDING_BOOKING_EXISTS:" + active.get(0));
        }

        Member member = entityManager.find(Member.class, memberId);
        if (member == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "회원을 찾을 수 없습니다.");
        }
        if (!member.isActive()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "활성 상태의 회원만 예매할 수 있습니다.");
        }

        // 합계 = 권종 할인 적용 후 좌석 가격의 합, 결제 기한 = 가장 이른 선점 만료
        BigDecimal totalAmount = BigDecimal.ZERO;
        LocalDateTime paymentDueAt = null;
        Map<Long, BigDecimal> unitPrices = new LinkedHashMap<>();

        for (ScheduleSeat seat : seats) {
            if (seat.getPrice() == null || seat.getPrice().compareTo(BigDecimal.ZERO) < 0) {
                throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                        "좌석 가격 정보가 올바르지 않습니다.");
            }
            BigDecimal unit = SeatPricing.price(seat, resolved.get(seat.getScheduleSeatId()));
            unitPrices.put(seat.getScheduleSeatId(), unit);
            totalAmount = totalAmount.add(unit);

            LocalDateTime expiresAt = seat.getHoldExpiresAt();
            if (paymentDueAt == null || expiresAt.isBefore(paymentDueAt)) {
                paymentDueAt = expiresAt;
            }
        }

        BigDecimal couponDiscount = BigDecimal.ZERO;
        BigDecimal pointUsed = BigDecimal.ZERO;
        BigDecimal finalAmount = totalAmount;

        Booking savedBooking = bookingRepository.save(new Booking(
                generateBookingNumber(), member, scheduleId, paymentDueAt,
                totalAmount, couponDiscount, pointUsed, finalAmount));

        List<BookingSeat> bookingSeats = new ArrayList<>();
        for (ScheduleSeat seat : seats) {
            Long id = seat.getScheduleSeatId();
            bookingSeats.add(new BookingSeat(
                    savedBooking, seat, seat.getSeatGrade(),
                    unitPrices.get(id), resolved.get(id)));
        }
        bookingSeatRepository.saveAll(bookingSeats);

        return savedBooking;
    }

    /**
     * 좌석이 현재 회원의 유효한 임시 선점인지 확인한다.
     */
    private void validateSeatHold(
            ScheduleSeat seat,
            Long memberId,
            LocalDateTime now
    ) {
        if (seat.getStatus() != ScheduleSeatStatus.HELD) {
            throw new BusinessException(ErrorCode.SEAT_HOLD_EXPIRED);
        }

        if (seat.getHeldMemberId() == null
                || !seat.getHeldMemberId().equals(memberId)) {
            throw new BusinessException(ErrorCode.SEAT_HELD_BY_OTHER);
        }

        LocalDateTime expiresAt = seat.getHoldExpiresAt();

        if (expiresAt == null || !expiresAt.isAfter(now)) {
            throw new BusinessException(ErrorCode.SEAT_HOLD_EXPIRED);
        }
    }

    /**
     * 예매 요청값 검증
     */
    private void validateRequest(
            List<Long> scheduleSeatIds,
            Long memberId
    ) {
        if (memberId == null || memberId <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "회원 정보가 올바르지 않습니다."
            );
        }

        if (scheduleSeatIds == null
                || scheduleSeatIds.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "예매할 좌석을 선택해 주세요."
            );
        }

        if (scheduleSeatIds.size() > MAX_BOOKING_SEATS) {
            throw BusinessException.withArgs(ErrorCode.SEAT_LIMIT_EXCEEDED, MAX_BOOKING_SEATS);
        }

        if (scheduleSeatIds.stream().anyMatch(
                id -> id == null || id <= 0
        )) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "좌석 ID가 올바르지 않습니다."
            );
        }
    }

    /**
     * 예매 번호 생성
     */
    private String generateBookingNumber() {
        return "TO" + UUID.randomUUID()
                .toString()
                .replace("-", "")
                .toUpperCase();
    }


    /**
     * 로그인 회원의 예매 목록 조회
     */
    @Transactional(readOnly = true)
    public List<BookingResponse> getMyBookings(Long memberId) {
        if (memberId == null || memberId <= 0) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }

        return bookingRepository
                .findAllByMember_IdOrderByCreatedAtDesc(memberId)
                .stream()
                .map(BookingResponse::from)
                .collect(Collectors.toList());
    }

    /**
     * 로그인 회원의 예매 상세 조회
     */
    @Transactional(readOnly = true)
    public BookingDetailResponse getMyBookingDetail(
            Long bookingId,
            Long memberId
    ) {
        if (bookingId == null || bookingId <= 0
                || memberId == null || memberId <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "예매 정보가 올바르지 않습니다."
            );
        }

        Booking booking = bookingRepository
                .findByBookingIdAndMember_Id(bookingId, memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND)
                );

        List<BookingSeatResponse> seats = bookingSeatRepository
                .findAllByBooking_BookingId(bookingId)
                .stream()
                .map(BookingSeatResponse::from)
                .collect(Collectors.toList());

        return BookingDetailResponse.from(booking, seats);
    }

    @Transactional(readOnly = true)
    public Optional<BookingResponse> findMyActivePending(Long memberId, Long scheduleId) {
        return bookingRepository
                .findActivePendingIds(memberId, scheduleId, BookingStatus.PENDING, LocalDateTime.now())
                .stream().findFirst()
                .flatMap(bookingRepository::findById)
                .map(BookingResponse::from);
    }
}
