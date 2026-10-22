package kr.co.ticketon.admin.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.co.ticketon.admin.constant.ScheduleStatusConst;
import kr.co.ticketon.admin.dto.AdminScheduleCreateRequest;
import kr.co.ticketon.admin.dto.AdminScheduleResponse;
import kr.co.ticketon.admin.dto.AdminScheduleUpdateRequest;
import kr.co.ticketon.admin.repository.AdminScheduleRepository;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.performance.entity.Performance;
import kr.co.ticketon.performance.repository.PerformanceRepository;
import kr.co.ticketon.schedule.entity.PerformanceSchedule;
import kr.co.ticketon.venue.entity.Venue;
import lombok.RequiredArgsConstructor;

/*
 * 관리자 회차 관리 (회차 등록·수정·취소만).
 * 좌석(schedule_seat) 관련 기능은 좌석·예매 기능 완성 후 연동한다 → TODO(좌석 연동) 참고
 * 다른 팀원 엔티티는 수정하지 않는다 → 변경은 AdminScheduleRepository의 UPDATE 쿼리로 처리
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminScheduleService {

    private final PerformanceRepository performanceRepository;   // 최현이 님 Repository (조회만)
    private final AdminScheduleRepository scheduleRepository;

    // ===================== 회차 목록 =====================

    public List<AdminScheduleResponse> getSchedules(String performanceId) {
        findPerformance(performanceId); // 없는 공연이면 404
        // TODO(좌석 연동): 회차별 전체·남은 좌석 수 함께 조회
        return scheduleRepository.findByPerformanceId(performanceId).stream()
                .map(AdminScheduleResponse::from)
                .toList();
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
        validateNotOverlap(venue.getVenueId(), request.startAt(), request.endAt(), null);

        // 3) 회차 저장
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

        // TODO(좌석 연동): 공연장의 활성 좌석(venue_seat)으로 schedule_seat 일괄 생성 (등급별 가격 포함)

        return AdminScheduleResponse.from(schedule);
    }

    // ===================== 회차 수정 =====================

    @Transactional
    public AdminScheduleResponse updateSchedule(Long scheduleId, AdminScheduleUpdateRequest request) {
        PerformanceSchedule schedule = findSchedule(scheduleId);
        if (ScheduleStatusConst.isCancelled(schedule.getStatus())) {
            throw new BusinessException(ErrorCode.SCHEDULE_ALREADY_CANCELLED);
        }

        validateTimes(request.startAt(), request.endAt(), request.bookingOpenAt(), request.bookingCloseAt());
        validateNotOverlap(schedule.getVenue().getVenueId(), request.startAt(), request.endAt(), scheduleId);

        // TODO(좌석 연동): 선점·예매된 좌석이 있으면 수정 불가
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
        return AdminScheduleResponse.from(findSchedule(scheduleId));
    }

    // ===================== 회차 취소 =====================

    @Transactional
    public AdminScheduleResponse cancelSchedule(Long scheduleId) {
        findSchedule(scheduleId); // 없는 회차면 404

        // TODO(좌석 연동): 선점·예매된 좌석이 있으면 취소 불가 (또는 일괄 환불 연동)
        int updated = scheduleRepository.cancel(scheduleId, ScheduleStatusConst.CANCELLED);
        if (updated == 0) {
            throw new BusinessException(ErrorCode.SCHEDULE_ALREADY_CANCELLED);
        }

        return AdminScheduleResponse.from(findSchedule(scheduleId));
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

    private void validateNotOverlap(String venueId, LocalDateTime startAt, LocalDateTime endAt,
                                    Long excludeScheduleId) {
        boolean overlap = scheduleRepository.existsOverlap(
                venueId, startAt, endAt, ScheduleStatusConst.CANCELLED, excludeScheduleId);
        if (overlap) {
            throw new BusinessException(ErrorCode.SCHEDULE_TIME_OVERLAP);
        }
    }
}