package kr.co.ticketon.admin.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.co.ticketon.admin.constant.ScheduleStatusConst;
import kr.co.ticketon.admin.dto.AdminAttentionSchedule;
import kr.co.ticketon.admin.dto.AdminOperationScheduleRow;
import kr.co.ticketon.admin.dto.AdminOperationsResponse;
import kr.co.ticketon.admin.dto.AdminScheduleStatusCount;
import kr.co.ticketon.admin.dto.AdminScheduleTicketCount;
import kr.co.ticketon.admin.repository.AdminOperationRepository;
import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.schedule.entity.PerformanceSchedule;
import kr.co.ticketon.seat.entity.ScheduleSeatStatus;
import kr.co.ticketon.ticket.entity.TicketStatus;
import lombok.RequiredArgsConstructor;

/*
 * 대시보드 "오늘 운영" (매출 같은 결과 숫자가 아니라 오늘 처리할 일).
 *  *  - 오늘 시작하는 회차: 좌석 판매율, 남은 좌석, 입장률
 *  - 처리할 일 숫자: 결제 대기 예매, 환불이 덜 끝난 취소 회차, 좌석 없는 예정 회차
 *  - 확인이 필요한 회차 목록 (각 최대 5건)
 * DB 변경 없이 기존 테이블만 조회한다. 쿼리 수는 회차 수와 상관없이 고정 (8번)
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminOperationService {

    private static final int SCHEDULE_LIMIT = 50;     // 오늘 회차 최대 수 (화면은 3개만 먼저 보이고 [더보기])
    private static final int ATTENTION_LIMIT = 5;     // 확인 필요 목록 종류별 최대 수
    private static final int NO_SEAT_DAYS = 14;       // 좌석 없는 회차를 찾을 기간 (오늘부터)

    private final AdminOperationRepository operationRepository;

    public AdminOperationsResponse getOperations() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime startOfToday = LocalDate.now().atStartOfDay();
        LocalDateTime startOfTomorrow = startOfToday.plusDays(1);
        String cancelled = ScheduleStatusConst.CANCELLED;

        // ===== 오늘 회차 =====
        List<PerformanceSchedule> schedules = operationRepository.findStartingBetween(
                startOfToday, startOfTomorrow, cancelled, PageRequest.of(0, SCHEDULE_LIMIT));
        List<AdminOperationScheduleRow> rows = toRows(schedules);

        // ===== 확인이 필요한 회차 =====
        List<AdminAttentionSchedule> attention = new ArrayList<>();
        attention.addAll(operationRepository.findRefundRemaining(
                cancelled, BookingStatus.CONFIRMED, PageRequest.of(0, ATTENTION_LIMIT)));
        attention.addAll(operationRepository.findWithoutSeats(
                now, now.plusDays(NO_SEAT_DAYS), cancelled, PageRequest.of(0, ATTENTION_LIMIT)));

        return new AdminOperationsResponse(
                operationRepository.countByBookingStatus(BookingStatus.PENDING),
                operationRepository.countRefundRemaining(cancelled, BookingStatus.CONFIRMED),
                operationRepository.countWithoutSeats(now, now.plusDays(NO_SEAT_DAYS), cancelled),
                rows,
                attention);
    }

    /* 회차 목록 + 좌석·티켓 집계를 회차 ID 로 합친다 */
    private List<AdminOperationScheduleRow> toRows(List<PerformanceSchedule> schedules) {
        if (schedules.isEmpty()) {
            return List.of();
        }
        List<Long> ids = schedules.stream().map(PerformanceSchedule::getScheduleId).toList();

        // 회차 ID → (상태 → 좌석 수)
        Map<Long, Map<ScheduleSeatStatus, Long>> seats = new HashMap<>();
        for (AdminScheduleStatusCount c : operationRepository.countSeatsByStatus(ids)) {
            seats.computeIfAbsent(c.scheduleId(), k -> new EnumMap<>(ScheduleSeatStatus.class))
                    .put(c.status(), c.seatCount());
        }

        // 회차 ID → 티켓 수
        Map<Long, AdminScheduleTicketCount> tickets = new HashMap<>();
        for (AdminScheduleTicketCount c : operationRepository.countTickets(ids, TicketStatus.USED, TicketStatus.CANCELLED)) {
            tickets.put(c.scheduleId(), c);
        }

        List<AdminOperationScheduleRow> rows = new ArrayList<>();
        for (PerformanceSchedule s : schedules) {
            Map<ScheduleSeatStatus, Long> byStatus = seats.getOrDefault(s.getScheduleId(), Map.of());
            long booked = byStatus.getOrDefault(ScheduleSeatStatus.BOOKED, 0L);
            long held = byStatus.getOrDefault(ScheduleSeatStatus.HELD, 0L);
            long blocked = byStatus.getOrDefault(ScheduleSeatStatus.BLOCKED, 0L);
            long available = byStatus.getOrDefault(ScheduleSeatStatus.AVAILABLE, 0L);
            AdminScheduleTicketCount t = tickets.get(s.getScheduleId());

            rows.add(new AdminOperationScheduleRow(
                    s.getScheduleId(),
                    s.getPerformance().getPerformanceId(),
                    s.getPerformance().getPrfnm(),
                    s.getVenue() != null ? s.getVenue().getFcltynm() : null,
                    s.getStartAt(),
                    s.getEndAt(),
                    booked + held + blocked + available,
                    booked,
                    held,
                    blocked,
                    available,
                    t == null ? 0L : t.issuedCount(),
                    t == null ? 0L : t.enteredCount()));
        }
        return rows;
    }
}