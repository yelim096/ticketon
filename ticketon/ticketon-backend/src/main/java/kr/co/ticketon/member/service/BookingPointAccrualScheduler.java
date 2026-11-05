package kr.co.ticketon.member.service;

import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** 관람 종료 후 확정 예매 포인트 적립 작업을 주기적으로 실행한다. */
@Slf4j
@Component
@RequiredArgsConstructor
public class BookingPointAccrualScheduler {

    private final JdbcTemplate jdbcTemplate;
    private final BookingPointAccrualService accrualService;

    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    public void accrueAfterPerformances() {
        List<Long> bookingIds = jdbcTemplate.queryForList("""
                SELECT b.booking_id
                FROM booking b
                JOIN performance_schedule ps ON ps.schedule_id = b.schedule_id
                JOIN payment p ON p.booking_id = b.booking_id
                WHERE b.status = 'CONFIRMED'
                  AND ps.end_at <= NOW(3)
                  AND p.status IN ('PAID', 'REFUNDED')
                GROUP BY b.booking_id
                HAVING SUM(GREATEST(p.amount - p.refund_amount, 0)) >= 50
                   AND NOT EXISTS (
                       SELECT 1
                       FROM point_history ph
                       WHERE ph.booking_id = b.booking_id
                         AND ph.type = ?
                   )
                """, Long.class, MemberPointService.TYPE_BOOKING_EARN);

        int accrued = 0;
        for (Long bookingId : bookingIds) {
            if (accrualService.accrue(bookingId)) {
                accrued++;
            }
        }
        if (accrued > 0) {
            log.info("관람 완료 예매 포인트 {}건 적립", accrued);
        }
    }
}
