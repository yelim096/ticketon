package kr.co.ticketon.admin.service;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.co.ticketon.admin.constant.ScheduleStatusConst;
import kr.co.ticketon.admin.dto.AdminSeatBlockResponse;
import kr.co.ticketon.admin.dto.AdminSeatStatusResponse;
import kr.co.ticketon.admin.dto.AdminSeatStatusRow;
import kr.co.ticketon.admin.repository.AdminScheduleRepository;
import kr.co.ticketon.admin.repository.AdminScheduleSeatRepository;
import kr.co.ticketon.admin.repository.AdminSeatBlockRepository;
import kr.co.ticketon.admin.repository.AdminSeatStatusRepository;
import kr.co.ticketon.admin.repository.AdminVenueSeatRepository;
import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.schedule.entity.PerformanceSchedule;
import kr.co.ticketon.seat.entity.ScheduleSeatStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/*
 * 회차별 좌석 현황 + 좌석 판매 중지·재개 (시야 방해석, 장비석, 초대석 확보 등).
 *
 * - 판매 중지: 판매 가능(AVAILABLE) 좌석만 → BLOCKED.
 *   선점 중(HELD)·예매 완료(BOOKED) 좌석은 회원 결제와 엮여 있어 건드리지 않는다 (skipped 로 알려 줌)
 * - 판매 재개: BLOCKED → AVAILABLE. 취소된 회차는 불가 (회차 취소 때 막은 좌석이 다시 팔리면 안 됨)
 * - BLOCKED 좌석은 회원 좌석 선택 화면에서 선택 불가로 보이고, 회차 목록의 "남은 좌석"에서도 빠진다
 * - 판매 중지 사유는 admin_seat_block 에 저장 (중지된 좌석만, 재개하면 삭제). 회차 취소로 막힌 좌석은 사유 없음
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminSeatStatusService {

    private static final List<BookingStatus> ACTIVE_BOOKING = List.of(BookingStatus.PENDING, BookingStatus.CONFIRMED);

    private final AdminScheduleRepository scheduleRepository;
    private final AdminScheduleSeatRepository scheduleSeatRepository;
    private final AdminVenueSeatRepository venueSeatRepository;
    private final AdminSeatStatusRepository seatStatusRepository;
    private final AdminSeatBlockRepository seatBlockRepository;      // 판매 중지 사유

    // ===================== 좌석 현황 =====================

    public AdminSeatStatusResponse getSeatStatus(Long scheduleId) {
        PerformanceSchedule schedule = findSchedule(scheduleId);

        List<AdminSeatStatusRow> seats = seatStatusRepository.findSeatStatus(scheduleId, ACTIVE_BOOKING);

        List<String> placeIds = scheduleSeatRepository.findPlaceIdsOfSchedule(scheduleId);
        String placeName = placeIds.isEmpty()
                ? null
                : venueSeatRepository.findPlaceName(placeIds.get(0)).orElse(null);

        return new AdminSeatStatusResponse(
                scheduleId,
                schedule.getPerformance().getPerformanceId(),
                schedule.getPerformance().getPrfnm(),
                schedule.getVenue() != null ? schedule.getVenue().getFcltynm() : null,
                placeName,
                schedule.getStartAt(),
                schedule.getStatus(),
                !ScheduleStatusConst.isCancelled(schedule.getStatus()),
                seats);
    }

    // ===================== 판매 중지·재개 =====================

    /* 판매 중지 + 실제로 중지된 좌석에 사유 저장 (같은 트랜잭션 → 사유 저장이 실패하면 중지도 취소) */
    @Transactional
    public AdminSeatBlockResponse block(Long scheduleId, List<Long> seatIds, String reason, Long adminId) {
        String trimmed = reason.trim();
        AdminSeatBlockResponse result = change(scheduleId, seatIds, ScheduleSeatStatus.AVAILABLE, ScheduleSeatStatus.BLOCKED);
        if (result.changed() > 0) {
            seatBlockRepository.saveReasons(scheduleId, new LinkedHashSet<>(seatIds), trimmed, adminId, LocalDateTime.now());
        }
        log.info("[관리자 좌석 판매 중지 사유] scheduleId={} adminId={} reason={}", scheduleId, adminId, trimmed);
        return result;
    }

    /* 판매 재개 + 풀린 좌석의 사유 삭제 */
    @Transactional
    public AdminSeatBlockResponse unblock(Long scheduleId, List<Long> seatIds) {
        AdminSeatBlockResponse result = change(scheduleId, seatIds, ScheduleSeatStatus.BLOCKED, ScheduleSeatStatus.AVAILABLE);
        if (result.changed() > 0) {
            seatBlockRepository.deleteReasons(scheduleId, new LinkedHashSet<>(seatIds));
        }
        return result;
    }

    // ===================== 내부 메서드 =====================

    private AdminSeatBlockResponse change(Long scheduleId, List<Long> seatIds,
                                          ScheduleSeatStatus from, ScheduleSeatStatus to) {
        PerformanceSchedule schedule = findSchedule(scheduleId);
        if (ScheduleStatusConst.isCancelled(schedule.getStatus())) {
            throw new BusinessException(ErrorCode.SCHEDULE_ALREADY_CANCELLED);
        }

        Set<Long> ids = new LinkedHashSet<>(seatIds);   // 같은 좌석이 두 번 와도 한 번만
        int changed = seatStatusRepository.changeStatus(
                scheduleId, ids, from, to, ScheduleStatusConst.CANCELLED, LocalDateTime.now());

        log.info("[관리자 좌석 {}] scheduleId={} 요청={} 변경={}",
                to == ScheduleSeatStatus.BLOCKED ? "판매 중지" : "판매 재개", scheduleId, ids.size(), changed);
        return new AdminSeatBlockResponse(ids.size(), changed, ids.size() - changed);
    }

    private PerformanceSchedule findSchedule(Long scheduleId) {
        return scheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SCHEDULE_NOT_FOUND));
    }
}