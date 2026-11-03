package kr.co.ticketon.admin.service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.co.ticketon.admin.constant.SuspiciousType;
import kr.co.ticketon.admin.dto.AdminBookingTimeRow;
import kr.co.ticketon.admin.dto.AdminSuspiciousCountRow;
import kr.co.ticketon.admin.dto.AdminSuspiciousResponse;
import kr.co.ticketon.admin.dto.AdminSuspiciousSeatRow;
import kr.co.ticketon.admin.repository.AdminScheduleRepository;
import kr.co.ticketon.admin.repository.AdminSuspiciousRepository;
import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.member.entity.Role;
import kr.co.ticketon.schedule.entity.PerformanceSchedule;
import lombok.RequiredArgsConstructor;

/*
 * 관리자 의심 예매 모니터링 (조회만).
 * 매크로·되팔이로 의심되는 회원을 4가지 기준(SuspiciousType)으로 골라서 보여준다.
 * 정지 처리는 여기서 하지 않고, 화면에서 회원 상세(곽예림 님 화면)로 이동해서 한다.
 *
 * 쿼리 3~4번: 회원별 건수 1 + 회차 좌석 1 + (필요할 때) 예매 시각 1 + (필요할 때) 회차 정보 1
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminSuspiciousService {

    private static final int DEFAULT_DAYS = 7;       // 기간을 안 고르면 최근 7일
    private static final int MAX_DAYS = 31;          // 너무 긴 기간은 막음 (한 번에 읽는 양 제한)
    private static final int MAX_RESULTS = 100;      // 화면에 보여줄 최대 회원 수
    private static final Duration BURST_WINDOW = Duration.ofMinutes(10);
    private static final String CANCELLED_BY_MEMBER = "MEMBER";   // 박지민 님 BookingCancelService 와 같은 값

    /* 좌석을 "가지고 있는" 예매 상태 = 결제 대기 + 확정 */
    private static final List<BookingStatus> HOLDING_STATUSES = List.of(BookingStatus.PENDING, BookingStatus.CONFIRMED);

    private final AdminSuspiciousRepository suspiciousRepository;
    private final AdminScheduleRepository scheduleRepository;     // 공연명·회차 시각 표시용 (조회만)

    public AdminSuspiciousResponse getSuspiciousMembers(LocalDate from, LocalDate to) {
        // ===== 1) 기간 정리 =====
        LocalDate end = to != null ? to : LocalDate.now();
        LocalDate start = from != null ? from : end.minusDays(DEFAULT_DAYS - 1);
        validatePeriod(start, end);

        LocalDateTime fromTime = start.atStartOfDay();
        LocalDateTime toTime = end.plusDays(1).atStartOfDay();   // 마지막 날 23:59:59 까지 포함

        // ===== 2) 회원별 건수 =====
        List<AdminSuspiciousCountRow> counts = suspiciousRepository.countByMember(
                fromTime, toTime, Role.USER,
                BookingStatus.CONFIRMED, BookingStatus.CANCELLED, BookingStatus.EXPIRED,
                CANCELLED_BY_MEMBER);

        // ===== 3) 한 회차 좌석 과다 → 회원별로 좌석이 가장 많은 회차 하나만 남김 =====
        Map<Long, AdminSuspiciousSeatRow> maxSeatByMember = suspiciousRepository.findSeatOverLimit(
                        fromTime, toTime, Role.USER, HOLDING_STATUSES,
                        SuspiciousType.SEAT_OVER_LIMIT.getThreshold())
                .stream()
                .collect(Collectors.toMap(
                        AdminSuspiciousSeatRow::memberId,
                        Function.identity(),
                        (a, b) -> a.seatCount() >= b.seatCount() ? a : b));   // 같은 회원이 여러 회차면 큰 쪽

        // ===== 4) 짧은 시간 연속 예매 → 예매 시도가 기준 이상인 회원만 계산 =====
        List<Long> burstCandidates = counts.stream()
                .filter(c -> SuspiciousType.BURST.isOver(c.bookingCount()))
                .map(AdminSuspiciousCountRow::memberId)
                .toList();
        Map<Long, Long> burstByMember = burstCandidates.isEmpty()
                ? Map.of()
                : maxBurstByMember(suspiciousRepository.findBookingTimes(burstCandidates, fromTime, toTime));

        // ===== 5) 공연명·회차 시각 (좌석 과다 회원이 있을 때만) =====
        Map<Long, PerformanceSchedule> schedules = maxSeatByMember.isEmpty()
                ? Map.of()
                : scheduleRepository.findWithPerformanceByIdIn(
                        maxSeatByMember.values().stream().map(AdminSuspiciousSeatRow::scheduleId).toList())
                .stream()
                .collect(Collectors.toMap(PerformanceSchedule::getScheduleId, Function.identity()));

        // ===== 6) 회원 한 명씩 사유를 붙이고, 사유가 있는 회원만 남김 =====
        List<AdminSuspiciousResponse.SuspiciousMember> members = counts.stream()
                .map(c -> toMember(c, maxSeatByMember.get(c.memberId()),
                        burstByMember.getOrDefault(c.memberId(), 0L), schedules))
                .filter(m -> !m.reasons().isEmpty())
                .sorted(Comparator
                        .comparingInt((AdminSuspiciousResponse.SuspiciousMember m) -> m.reasons().size()).reversed()
                        .thenComparing(Comparator.comparingLong(AdminSuspiciousResponse.SuspiciousMember::bookingCount).reversed()))
                .limit(MAX_RESULTS)
                .toList();

        List<AdminSuspiciousResponse.Rule> rules = Arrays.stream(SuspiciousType.values())
                .map(AdminSuspiciousResponse.Rule::of)
                .toList();

        return new AdminSuspiciousResponse(start, end, rules, members);
    }

    // ===================== 내부 메서드 =====================

    private AdminSuspiciousResponse.SuspiciousMember toMember(AdminSuspiciousCountRow c,
                                                              AdminSuspiciousSeatRow seat,
                                                              long burst,
                                                              Map<Long, PerformanceSchedule> schedules) {
        long bookingCount = nz(c.bookingCount());
        long cancelOrExpired = nz(c.memberCancelCount()) + nz(c.expiredCount());
        long maxSeats = seat != null ? seat.seatCount() : 0L;

        List<SuspiciousType> reasons = new ArrayList<>();
        if (SuspiciousType.MANY_BOOKINGS.isOver(bookingCount)) reasons.add(SuspiciousType.MANY_BOOKINGS);
        if (SuspiciousType.REPEAT_CANCEL.isOver(cancelOrExpired)) reasons.add(SuspiciousType.REPEAT_CANCEL);
        if (SuspiciousType.SEAT_OVER_LIMIT.isOver(maxSeats)) reasons.add(SuspiciousType.SEAT_OVER_LIMIT);
        if (SuspiciousType.BURST.isOver(burst)) reasons.add(SuspiciousType.BURST);

        PerformanceSchedule schedule = seat != null ? schedules.get(seat.scheduleId()) : null;

        return new AdminSuspiciousResponse.SuspiciousMember(
                c.memberId(), c.loginId(), c.nickname(), c.memberStatus(),
                bookingCount, nz(c.confirmedCount()), nz(c.memberCancelCount()), nz(c.expiredCount()),
                maxSeats,
                schedule != null ? schedule.getPerformance().getPrfnm() : null,
                schedule != null ? schedule.getStartAt() : null,
                burst,
                c.lastBookingAt(),
                reasons);
    }

    /*
     * 회원별 "10분 안에 몇 건까지 예매했는지" 최대값 (슬라이딩 윈도우).
     * rows 는 회원 → 시간순으로 정렬돼 있다.
     * 예) 10:00, 10:03, 10:08, 10:15 → [10:00~10:08] 3건이 최대 (10:15 는 10:00 과 15분 차이라 같은 창에 못 들어감)
     */
    private Map<Long, Long> maxBurstByMember(List<AdminBookingTimeRow> rows) {
        Map<Long, List<LocalDateTime>> timesByMember = rows.stream()
                .collect(Collectors.groupingBy(AdminBookingTimeRow::memberId,
                        Collectors.mapping(AdminBookingTimeRow::createdAt, Collectors.toList())));

        Map<Long, Long> result = new HashMap<>();
        timesByMember.forEach((memberId, times) -> {
            int left = 0;
            int max = 0;
            for (int right = 0; right < times.size(); right++) {
                // 창의 맨 앞(left)이 맨 뒤(right)보다 10분 넘게 앞서면 앞을 한 칸씩 당긴다
                while (Duration.between(times.get(left), times.get(right)).compareTo(BURST_WINDOW) > 0) {
                    left++;
                }
                max = Math.max(max, right - left + 1);
            }
            result.put(memberId, (long) max);
        });
        return result;
    }

    /* 시작 ≤ 종료, 최대 31일 */
    private void validatePeriod(LocalDate start, LocalDate end) {
        if (start.isAfter(end)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
        if (ChronoUnit.DAYS.between(start, end) + 1 > MAX_DAYS) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
    }

    /* sum() 결과는 줄이 없으면 null 일 수 있어서 0 으로 */
    private static long nz(Long value) {
        return value != null ? value : 0L;
    }
}