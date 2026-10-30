package kr.co.ticketon.admin.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.co.ticketon.admin.constant.ScheduleStatusConst;
import kr.co.ticketon.admin.dto.AdminScheduleBulkRequest;
import kr.co.ticketon.admin.dto.AdminScheduleBulkRequest.Slot;
import kr.co.ticketon.admin.dto.AdminScheduleBulkResponse;
import kr.co.ticketon.admin.dto.AdminScheduleBulkResponse.Item;
import kr.co.ticketon.admin.dto.AdminScheduleBulkResponse.Skipped;
import kr.co.ticketon.admin.repository.AdminScheduleRepository;
import kr.co.ticketon.admin.service.AdminScheduleSeatService.SeatPlan;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.performance.entity.Performance;
import kr.co.ticketon.performance.repository.PerformanceRepository;
import kr.co.ticketon.schedule.entity.PerformanceSchedule;
import kr.co.ticketon.venue.entity.Venue;
import lombok.RequiredArgsConstructor;

/*
 * 회차 일괄 등록 (요일·시간 규칙으로 여러 회차를 한 번에).
 *
 * 한 건 등록(AdminScheduleService.createSchedule)과 같은 기준으로 검사하지만,
 * 문제가 있는 날 하나 때문에 전체를 실패시키지 않고 "그 날만 건너뛰고 이유를 알려준다".
 *  - 이미 지난 시간
 *  - 예매 마감(공연 N분 전)이 예매 오픈보다 빠르거나 같음
 *  - 기존 회차와 시간이 겹침 / 같이 등록하는 회차끼리 겹침
 *  - 같은 홀(세부 공연장)에 다른 공연 회차가 있음
 * 기간(fromDate~toDate)이 공연 기간 밖이면 요청 자체를 거절한다 (화면에서 고친 뒤 다시)
 *
 * 회차 좌석(schedule_seat)은 한 건 등록과 같은 방식으로 회차마다 만든다 (AdminScheduleSeatService)
 * 가격이 없는 등급이 있으면 미리보기 단계에서부터 막는다 (등록 직전에 알게 되지 않도록)
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminScheduleBulkService {

    /* 한 번에 만들 수 있는 최대 회차 수 (실수로 몇 년 치를 만드는 것 방지) */
    public static final int MAX_SCHEDULES = 200;

    private final PerformanceRepository performanceRepository;   // 최현이 님 Repository (조회만)
    private final AdminScheduleRepository scheduleRepository;
    private final AdminScheduleSeatService scheduleSeatService;

    @Transactional
    public AdminScheduleBulkResponse create(String performanceId, AdminScheduleBulkRequest request) {
        Performance performance = performanceRepository.findById(performanceId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PERFORMANCE_NOT_FOUND));
        Venue venue = performance.getVenue();
        if (venue == null) {
            throw new BusinessException(ErrorCode.SCHEDULE_VENUE_REQUIRED);
        }
        validatePeriod(performance, request.fromDate(), request.toDate());

        // 좌석 홀·등급별 가격 (미리보기에서도 검사)
        SeatPlan seatPlan = scheduleSeatService.plan(performance, request.seatPrices());

        // 1) 규칙으로 공연 시작 시각 목록 만들기 (같은 시각이 두 번 나오면 한 번만)
        TreeSet<LocalDateTime> starts = expand(request.fromDate(), request.toDate(), request.slots());
        if (starts.isEmpty()) {
            throw invalidTime("고른 기간 안에 해당 요일이 없습니다.");
        }
        if (starts.size() > MAX_SCHEDULES) {
            throw BusinessException.withArgs(ErrorCode.SCHEDULE_BULK_TOO_MANY, MAX_SCHEDULES);
        }

        // 2) 이 공연의 취소되지 않은 기존 회차 (겹침 검사용, 쿼리 1번)
        List<PerformanceSchedule> existing = scheduleRepository.findByPerformanceId(performanceId).stream()
                .filter(s -> !ScheduleStatusConst.isCancelled(s.getStatus()))
                .toList();

        // 2-1) 같은 홀을 쓰는 다른 공연 회차 (기간 전체를 쿼리 1번으로)
        List<PerformanceSchedule> placeBusy = scheduleSeatService.findOverlapInPlace(
                seatPlan.placeId(), starts.first(), starts.last().plusMinutes(request.runningMinutes()), null);

        // 3) 날짜별로 검사 → 통과한 것만 created, 아니면 skipped
        LocalDateTime now = LocalDateTime.now();
        List<Item> accepted = new ArrayList<>();
        List<Skipped> skipped = new ArrayList<>();

        for (LocalDateTime startAt : starts) {
            LocalDateTime endAt = startAt.plusMinutes(request.runningMinutes());
            LocalDateTime closeAt = startAt.minusMinutes(request.closeMinutesBefore());

            String reason = null;
            if (startAt.isBefore(now)) {
                reason = "이미 지난 시간";
            } else if (!request.bookingOpenAt().isBefore(closeAt)) {
                reason = "예매 마감이 예매 오픈보다 빠름";
            } else if (existing.stream().anyMatch(s -> overlaps(s.getStartAt(), s.getEndAt(), startAt, endAt))) {
                reason = "기존 회차와 시간이 겹침";
            } else if (placeBusy.stream().anyMatch(s -> overlaps(s.getStartAt(), s.getEndAt(), startAt, endAt))) {
                reason = "같은 공연장에 다른 공연 회차가 있음";
            } else if (accepted.stream().anyMatch(i -> overlaps(i.startAt(), i.endAt(), startAt, endAt))) {
                reason = "같이 등록하는 회차와 시간이 겹침";
            }

            if (reason != null) {
                skipped.add(new Skipped(startAt, reason));
            } else {
                accepted.add(new Item(null, startAt, endAt, request.bookingOpenAt(), closeAt));
            }
        }

        // 4) 미리보기면 여기서 끝 (저장 안 함)
        if (request.dryRun() || accepted.isEmpty()) {
            return AdminScheduleBulkResponse.of(request.dryRun(), accepted, skipped);
        }

        // 5) 저장 (한 트랜잭션: 중간에 실패하면 전부 취소)
        List<PerformanceSchedule> toSave = accepted.stream()
                .map(i -> PerformanceSchedule.builder()
                        .performance(performance)
                        .venue(venue)
                        .startAt(i.startAt())
                        .endAt(i.endAt())
                        .bookingOpenAt(i.bookingOpenAt())
                        .bookingCloseAt(i.bookingCloseAt())
                        .status(ScheduleStatusConst.SCHEDULED)
                        .build())
                .toList();
        List<PerformanceSchedule> saved = scheduleRepository.saveAll(toSave);
        scheduleRepository.flush();   // 좌석 INSERT 가 회차 ID 를 참조하므로 회차를 먼저 DB 에 반영

        // 6) 회차 좌석 생성 (회차 × 등급 마다 INSERT ... SELECT 1번)
        scheduleSeatService.createSeats(saved.stream().map(PerformanceSchedule::getScheduleId).toList(), seatPlan);

        List<Item> created = saved.stream()
                .map(s -> new Item(s.getScheduleId(), s.getStartAt(), s.getEndAt(),
                        s.getBookingOpenAt(), s.getBookingCloseAt()))
                .toList();
        return AdminScheduleBulkResponse.of(false, created, skipped);
    }

    // ===================== 내부 메서드 =====================

    /* 기간 안의 날짜마다, 요일이 맞는 규칙의 시작 시각을 만든다 */
    private TreeSet<LocalDateTime> expand(LocalDate from, LocalDate to, List<Slot> slots) {
        TreeSet<LocalDateTime> starts = new TreeSet<>();
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            for (Slot slot : slots) {
                if (slot.days().contains(day.getDayOfWeek())) {
                    starts.add(LocalDateTime.of(day, slot.startTime().withSecond(0).withNano(0)));
                }
            }
            if (starts.size() > MAX_SCHEDULES) {
                break;   // 이미 최대를 넘었으면 더 만들 필요 없음
            }
        }
        return starts;
    }

    /* 시작일 ≤ 종료일, 그리고 공연 기간 안 */
    private void validatePeriod(Performance performance, LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw invalidTime("종료일은 시작일과 같거나 뒤여야 합니다.");
        }
        LocalDate perfFrom = performance.getPrfpdfrom();
        LocalDate perfTo = performance.getPrfpdto();
        if ((perfFrom != null && from.isBefore(perfFrom)) || (perfTo != null && to.isAfter(perfTo))) {
            throw invalidTime("기간은 공연 기간(" + perfFrom + " ~ " + perfTo + ") 안에서 골라 주세요.");
        }
    }

    /* 겹침: 기존.start < 새.end AND 기존.end > 새.start (한 건 등록의 existsOverlap 과 같은 조건) */
    private boolean overlaps(LocalDateTime aStart, LocalDateTime aEnd, LocalDateTime bStart, LocalDateTime bEnd) {
        return aStart.isBefore(bEnd) && aEnd.isAfter(bStart);
    }

    private BusinessException invalidTime(String reason) {
        return BusinessException.withArgs(ErrorCode.INVALID_SCHEDULE_TIME, reason);
    }
}