package kr.co.ticketon.admin.service;

import java.time.LocalDateTime;
import java.time.LocalDate;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.co.ticketon.admin.constant.ScheduleStatusConst;
import kr.co.ticketon.admin.dto.AdminScheduleCreateRequest;
import kr.co.ticketon.admin.dto.AdminSeatPriceResponse;
import kr.co.ticketon.admin.dto.AdminScheduleResponse;
import kr.co.ticketon.admin.dto.AdminScheduleSeatCount;
import kr.co.ticketon.admin.dto.AdminScheduleUpdateRequest;
import kr.co.ticketon.admin.repository.AdminScheduleRepository;
import kr.co.ticketon.admin.repository.AdminScheduleSeatRepository;
import kr.co.ticketon.admin.service.AdminScheduleSeatService.SeatPlan;
import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.performance.entity.Performance;
import kr.co.ticketon.performance.repository.PerformanceRepository;
import kr.co.ticketon.schedule.entity.PerformanceSchedule;
import kr.co.ticketon.seat.entity.ScheduleSeatStatus;
import kr.co.ticketon.venue.entity.Venue;
import lombok.RequiredArgsConstructor;

/*
 * 관리자 회차 관리 (등록·수정·취소).
 * 등록하면 회차 좌석(schedule_seat)을 만들고, 취소하면 좌석 판매를 중지한다 → AdminScheduleSeatService
 * 예매·선점이 있는 회차는 수정·취소할 수 없다
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminScheduleService {

    /* 이 상태의 예매가 하나라도 있으면 회차를 수정·취소할 수 없다 */
    private static final List<BookingStatus> ACTIVE_BOOKING_STATUSES =
            List.of(BookingStatus.PENDING, BookingStatus.CONFIRMED);

    private final PerformanceRepository performanceRepository;   // 최현이 님 Repository (조회만)
    private final AdminScheduleRepository scheduleRepository;
    private final AdminScheduleSeatRepository scheduleSeatRepository;
    private final AdminScheduleSeatService scheduleSeatService;

    // ===================== 회차 목록 =====================

    public List<AdminScheduleResponse> getSchedules(String performanceId) {
        findPerformance(performanceId); // 없는 공연이면 404

        List<PerformanceSchedule> schedules = scheduleRepository.findByPerformanceId(performanceId);
        Map<Long, AdminScheduleSeatCount> seatCounts = countSeats(
                schedules.stream().map(PerformanceSchedule::getScheduleId).toList());

        return schedules.stream()
                .map(s -> AdminScheduleResponse.from(s, seatCounts.get(s.getScheduleId())))
                .toList();
    }

    // ===================== 회차 등록 화면: 좌석 등급별 가격 =====================

    /* 좌석을 만들 홀 + 등급별 좌석 수 + 가격 안내에서 읽은 가격 (회차 등록·일괄 등록 폼에 미리 채움) */
    public AdminSeatPriceResponse getSeatPrices(String performanceId) {
        Performance performance = findPerformance(performanceId);
        if (performance.getVenue() == null) {
            throw new BusinessException(ErrorCode.SCHEDULE_VENUE_REQUIRED);
        }
        return scheduleSeatService.preview(performance);
    }

    // ===================== 회차 등록 =====================

    @Transactional
    public AdminScheduleResponse createSchedule(String performanceId, AdminScheduleCreateRequest request) {
        Performance performance = findPerformance(performanceId);

        // 1) 공연장 확인
        Venue venue = performance.getVenue();
        if (venue == null) {
            throw new BusinessException(ErrorCode.SCHEDULE_VENUE_REQUIRED);
        }

        // 2) 시간 검증
        validateTimes(request.startAt(), request.endAt(), request.bookingOpenAt(), request.bookingCloseAt());
        validateInPeriod(performance, request.startAt());
        validateNotOverlap(performance.getPerformanceId(), request.startAt(), request.endAt(), null);

        // 3) 좌석 홀·등급별 가격 확정 (가격 없는 등급이 있으면 여기서 막힘 → 회차도 저장 안 됨)
        SeatPlan seatPlan = scheduleSeatService.plan(performance, request.seatPrices());

        // 4) 같은 홀에 시간이 겹치는 다른 공연 회차가 있는지
        scheduleSeatService.validatePlaceFree(seatPlan.placeId(), request.startAt(), request.endAt(), null);

        // 5) 회차 저장
        PerformanceSchedule schedule = PerformanceSchedule.builder()
                .performance(performance)
                .venue(venue)
                .startAt(request.startAt())
                .endAt(request.endAt())
                .bookingOpenAt(request.bookingOpenAt())
                .bookingCloseAt(request.bookingCloseAt())
                .status(ScheduleStatusConst.SCHEDULED)
                .build();
        scheduleRepository.save(schedule);
        scheduleRepository.flush();   // 좌석 INSERT 가 회차 ID 를 참조하므로 회차를 먼저 DB 에 반영

        // 6) 회차 좌석 생성 (좌석 정보가 없는 공연장이면 건너뜀 → 0 / 0)
        scheduleSeatService.createSeats(List.of(schedule.getScheduleId()), seatPlan);

        return toResponse(schedule);
    }

    // ===================== 회차 수정 =====================

    @Transactional
    public AdminScheduleResponse updateSchedule(Long scheduleId, AdminScheduleUpdateRequest request) {
        PerformanceSchedule schedule = findSchedule(scheduleId);
        if (ScheduleStatusConst.isCancelled(schedule.getStatus())) {
            throw new BusinessException(ErrorCode.SCHEDULE_ALREADY_CANCELLED);
        }

        validateNoActiveReservation(scheduleId);
        validateTimes(request.startAt(), request.endAt(), request.bookingOpenAt(), request.bookingCloseAt());
        validateInPeriod(schedule.getPerformance(), request.startAt());
        validateNotOverlap(schedule.getPerformance().getPerformanceId(), request.startAt(), request.endAt(), scheduleId);
        scheduleSeatService.validatePlaceFree(
                scheduleSeatService.placeOfSchedule(scheduleId), request.startAt(), request.endAt(), scheduleId);

        int updated = scheduleRepository.updateTimes(
                scheduleId,
                request.startAt(), request.endAt(),
                request.bookingOpenAt(), request.bookingCloseAt(),
                ScheduleStatusConst.CANCELLED);

        // 위에서 확인한 뒤 그 사이에 다른 관리자가 취소한 경우
        if (updated == 0) {
            throw new BusinessException(ErrorCode.SCHEDULE_ALREADY_CANCELLED);
        }

        // clearAutomatically로 영속성 컨텍스트가 비워졌으니 다시 조회해서 응답
        return toResponse(findSchedule(scheduleId));
    }

    // ===================== 회차 취소 =====================

    @Transactional
    public AdminScheduleResponse cancelSchedule(Long scheduleId) {
        PerformanceSchedule schedule = findSchedule(scheduleId); // 없는 회차면 404
        if (ScheduleStatusConst.isCancelled(schedule.getStatus())) {
            throw new BusinessException(ErrorCode.SCHEDULE_ALREADY_CANCELLED);
        }

        // 예매·선점이 없을 때만 (예매가 있는 회차는 AdminScheduleCancelService.cancelWithRefund 로 일괄 환불)
        validateNoActiveReservation(scheduleId);

        int updated = scheduleRepository.cancel(scheduleId, ScheduleStatusConst.CANCELLED);
        if (updated == 0) {
            throw new BusinessException(ErrorCode.SCHEDULE_ALREADY_CANCELLED);
        }

        // 취소된 회차 좌석 판매 중지 (AVAILABLE·만료된 HELD → BLOCKED)
        scheduleSeatService.blockSeats(scheduleId);

        return toResponse(findSchedule(scheduleId));
    }

    // ===================== 내부 메서드 =====================

    private Performance findPerformance(String performanceId) {
        return performanceRepository.findById(performanceId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PERFORMANCE_NOT_FOUND));
    }

    private PerformanceSchedule findSchedule(Long scheduleId) {
        return scheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SCHEDULE_NOT_FOUND));
    }

    /* 회차 하나의 응답 (좌석 수 포함) */
    private AdminScheduleResponse toResponse(PerformanceSchedule schedule) {
        Map<Long, AdminScheduleSeatCount> seatCounts = countSeats(List.of(schedule.getScheduleId()));
        return AdminScheduleResponse.from(schedule, seatCounts.get(schedule.getScheduleId()));
    }

    /* 회차 ID 목록 → { 회차 ID : 좌석 수 } (쿼리 1번) */
    private Map<Long, AdminScheduleSeatCount> countSeats(List<Long> scheduleIds) {
        if (scheduleIds.isEmpty()) {
            return Map.of(); // 빈 IN () 쿼리 방지
        }
        return scheduleSeatRepository.countBySchedules(
                        scheduleIds, ScheduleSeatStatus.AVAILABLE, ScheduleSeatStatus.HELD, LocalDateTime.now())
                .stream()
                .collect(Collectors.toMap(AdminScheduleSeatCount::scheduleId, Function.identity()));
    }

    /* 결제 대기·확정 예매가 있거나, 예매 완료·선점 중인 좌석이 있으면 수정·취소 불가 */
    private void validateNoActiveReservation(Long scheduleId) {
        boolean hasBooking = scheduleSeatRepository.existsActiveBooking(scheduleId, ACTIVE_BOOKING_STATUSES);
        boolean hasHeldOrBookedSeat = scheduleSeatRepository.existsHeldOrBookedSeat(
                scheduleId, ScheduleSeatStatus.HELD, ScheduleSeatStatus.BOOKED, LocalDateTime.now());

        if (hasBooking || hasHeldOrBookedSeat) {
            throw new BusinessException(ErrorCode.SCHEDULE_HAS_RESERVATIONS);
        }
    }

    /* 예매 오픈 < 예매 마감 ≤ 공연 시작 < 공연 종료, 공연 시작은 현재 이후 */
    private void validateTimes(LocalDateTime startAt, LocalDateTime endAt,
                               LocalDateTime openAt, LocalDateTime closeAt) {
        if (!startAt.isBefore(endAt)) {
            throw invalidTime("공연 종료 일시는 시작 일시보다 뒤여야 합니다.");
        }
        if (!openAt.isBefore(closeAt)) {
            throw invalidTime("예매 마감 일시는 예매 오픈 일시보다 뒤여야 합니다.");
        }
        if (closeAt.isAfter(startAt)) {
            throw invalidTime("예매 마감 일시는 공연 시작 일시보다 늦을 수 없습니다.");
        }
        if (startAt.isBefore(LocalDateTime.now())) {
            throw invalidTime("이미 지난 시간으로는 회차를 등록·수정할 수 없습니다.");
        }
    }

    private BusinessException invalidTime(String reason) {
        return BusinessException.withArgs(ErrorCode.INVALID_SCHEDULE_TIME, reason);
    }

    /*
     * 회차 시작일이 공연 기간(prfpdfrom ~ prfpdto) 안인지.
     * 공연 수정(AdminPerformanceService)은 "기간 밖 회차가 있으면 수정 불가"로 막으므로, 회차도 같은 기준으로 맞춘다
     */
    private void validateInPeriod(Performance performance, LocalDateTime startAt) {
        LocalDate from = performance.getPrfpdfrom();
        LocalDate to = performance.getPrfpdto();
        LocalDate day = startAt.toLocalDate();
        if ((from != null && day.isBefore(from)) || (to != null && day.isAfter(to))) {
            throw invalidTime("회차 날짜는 공연 기간(" + from + " ~ " + to + ") 안이어야 합니다.");
        }
    }

    private void validateNotOverlap(String performanceId, LocalDateTime startAt, LocalDateTime endAt,
                                    Long excludeScheduleId) {
        boolean overlap = scheduleRepository.existsOverlap(
                performanceId, startAt, endAt, ScheduleStatusConst.CANCELLED, excludeScheduleId);
        if (overlap) {
            throw new BusinessException(ErrorCode.SCHEDULE_TIME_OVERLAP);
        }
    }
}