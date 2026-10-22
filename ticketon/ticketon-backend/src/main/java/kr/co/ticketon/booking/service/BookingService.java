package kr.co.ticketon.booking.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import kr.co.ticketon.booking.dto.BookingDetailResponse;
import kr.co.ticketon.booking.dto.BookingResponse;
import kr.co.ticketon.booking.dto.BookingSeatResponse;
import kr.co.ticketon.booking.entity.BookingStatus;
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

@Service
public class BookingService {

    private static final int MAX_BOOKING_SEATS = 4;

    private final BookingRepository bookingRepository;
    private final BookingSeatRepository bookingSeatRepository;
    private final ScheduleSeatRepository scheduleSeatRepository;
    private final EntityManager entityManager;

    public BookingService(
            BookingRepository bookingRepository,
            BookingSeatRepository bookingSeatRepository,
            ScheduleSeatRepository scheduleSeatRepository,
            EntityManager entityManager
    ) {
        this.bookingRepository = bookingRepository;
        this.bookingSeatRepository = bookingSeatRepository;
        this.scheduleSeatRepository = scheduleSeatRepository;
        this.entityManager = entityManager;
    }

    /**
     * 임시 선점한 좌석으로 결제 대기 예매를 생성한다.
     *
     * 좌석 상태는 HELD로 유지하며, 실제 결제 성공 시
     * 별도의 결제 처리 로직에서 BOOKED로 변경한다.
     */
    @Transactional
    public Booking createPendingBooking(
            List<Long> scheduleSeatIds,
            Long memberId
    ) {
        validateRequest(scheduleSeatIds, memberId);

        LocalDateTime now = LocalDateTime.now();

        // 중복 좌석 ID 검사
        Set<Long> uniqueIds = new HashSet<>(scheduleSeatIds);

        if (uniqueIds.size() != scheduleSeatIds.size()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "동일한 좌석을 중복으로 선택할 수 없습니다."
            );
        }

        // 요청한 좌석을 비관적 락으로 조회
        List<ScheduleSeat> seats =
                scheduleSeatRepository.findAllByIdsWithLock(scheduleSeatIds);

        if (seats.size() != scheduleSeatIds.size()) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "요청한 좌석 중 존재하지 않는 좌석이 있습니다."
            );
        }

        // 모든 좌석을 먼저 검증한다.
        // 하나라도 실패하면 예매를 생성하지 않는다.
        for (ScheduleSeat seat : seats) {
            validateSeatHold(seat, memberId, now);
        }

        // 모든 좌석이 동일한 공연 회차에 속하는지 확인한다.
        Long scheduleId = seats.get(0).getSchedule().getScheduleId();

        for (ScheduleSeat seat : seats) {
            Long seatScheduleId = seat.getSchedule().getScheduleId();

            if (!scheduleId.equals(seatScheduleId)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "서로 다른 공연 회차의 좌석은 함께 예매할 수 없습니다."
                );
            }
        }

        // 회원 조회 및 회원 상태 확인
        Member member = entityManager.find(Member.class, memberId);

        if (member == null) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "회원을 찾을 수 없습니다."
            );
        }

        if (!member.isActive()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "활성 상태의 회원만 예매할 수 있습니다."
            );
        }

        // 좌석 금액 합산 및 결제 기한 계산
        BigDecimal totalAmount = BigDecimal.ZERO;
        LocalDateTime paymentDueAt = null;

        for (ScheduleSeat seat : seats) {
            if (seat.getPrice() == null
                    || seat.getPrice().compareTo(BigDecimal.ZERO) < 0) {
                throw new ResponseStatusException(
                        HttpStatus.INTERNAL_SERVER_ERROR,
                        "좌석 가격 정보가 올바르지 않습니다."
                );
            }

            totalAmount = totalAmount.add(seat.getPrice());

            LocalDateTime expiresAt = seat.getHoldExpiresAt();

            if (paymentDueAt == null || expiresAt.isBefore(paymentDueAt)) {
                paymentDueAt = expiresAt;
            }
        }

        // 현재 할인 기능은 연결 전이므로 할인 금액은 0원
        BigDecimal couponDiscount = BigDecimal.ZERO;
        BigDecimal pointUsed = BigDecimal.ZERO;
        BigDecimal finalAmount = totalAmount;

        // 예매 번호 생성
        String bookingNumber = generateBookingNumber();

        // 결제 대기 예매 생성
        Booking booking = new Booking(
                bookingNumber,
                member,
                scheduleId,
                paymentDueAt,
                totalAmount,
                couponDiscount,
                pointUsed,
                finalAmount
        );

        Booking savedBooking = bookingRepository.save(booking);

        // 예매 좌석 내역 생성
        List<BookingSeat> bookingSeats = new ArrayList<>();

        for (ScheduleSeat seat : seats) {
            BookingSeat bookingSeat = new BookingSeat(
                    savedBooking,
                    seat,
                    seat.getSeatGrade(),
                    seat.getPrice()
            );

            bookingSeats.add(bookingSeat);
        }

        bookingSeatRepository.saveAll(bookingSeats);

        // 이 단계에서는 좌석 상태를 BOOKED로 변경하지 않는다.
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
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "임시 선점 상태가 아닌 좌석이 포함되어 있습니다."
            );
        }

        if (seat.getHeldMemberId() == null
                || !seat.getHeldMemberId().equals(memberId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "다른 회원이 선점한 좌석은 예매할 수 없습니다."
            );
        }

        LocalDateTime expiresAt = seat.getHoldExpiresAt();

        if (expiresAt == null || !expiresAt.isAfter(now)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "좌석 임시 선점 시간이 만료되었습니다. 좌석을 다시 선택해 주세요."
            );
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
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "한 번에 최대 4개 좌석까지 예매할 수 있습니다."
            );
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
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "회원 인증 정보가 올바르지 않습니다."
            );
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
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "예매 내역을 찾을 수 없습니다."
                ));

        List<BookingSeatResponse> seats = bookingSeatRepository
                .findAllByBooking_BookingId(bookingId)
                .stream()
                .map(BookingSeatResponse::from)
                .collect(Collectors.toList());

        return BookingDetailResponse.from(booking, seats);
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

        // 본인 예매만 조회하며, 변경을 위해 잠금을 요청한다.
        Booking booking = bookingRepository
                .findByBookingIdAndMemberIdWithLock(bookingId, memberId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "예매 내역을 찾을 수 없습니다."
                ));

        // 현재는 결제 대기 예매의 취소만 허용한다.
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

        // 좌석을 잠근 뒤 실제 선점 상태와 회원을 확인한다.
        if (!scheduleSeatIds.isEmpty()) {
            List<ScheduleSeat> scheduleSeats =
                    scheduleSeatRepository.findAllByIdsWithLock(scheduleSeatIds);

            for (ScheduleSeat seat : scheduleSeats) {
                seat.releaseHoldByMember(memberId);
            }
        }


        // 결제 기한이 지났는지 확인한다.
        LocalDateTime now = LocalDateTime.now();

        if (booking.getPaymentDueAt() != null
                && !booking.getPaymentDueAt().isAfter(now)) {

            // 만료된 예매의 좌석도 본인 소유인지 확인한 뒤 해제한다.
            if (!scheduleSeatIds.isEmpty()) {
                List<ScheduleSeat> scheduleSeats =
                        scheduleSeatRepository.findAllByIdsWithLock(scheduleSeatIds);

                for (ScheduleSeat seat : scheduleSeats) {
                    seat.releaseHoldByMember(memberId);
                }
            }

            // 자동 만료와 동일한 상태로 처리한다.
            booking.expire();

        } else {
            // 결제 기한이 남아 있으면 회원의 취소 요청으로 처리한다.
            booking.cancel(
                    "MEMBER",
                    BigDecimal.ZERO
            );
        }

        return BookingResponse.from(booking);
    }
}
