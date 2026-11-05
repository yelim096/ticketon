package kr.co.ticketon.member.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class BookingPointAccrualService {

    private static final BigDecimal ACCRUAL_RATE = new BigDecimal("0.02");

    private final JdbcTemplate jdbcTemplate;
    private final MemberPointService memberPointService;

    @Transactional
    public boolean accrue(Long bookingId) {
        List<BookingRef> bookings = jdbcTemplate.query("""
                SELECT member_id, schedule_id, status
                FROM booking
                WHERE booking_id = ?
                FOR UPDATE
                """, (rs, rowNum) -> new BookingRef(
                rs.getLong("member_id"), rs.getLong("schedule_id"), rs.getString("status")), bookingId);
        if (bookings.isEmpty()) {
            return false;
        }

        BookingRef booking = bookings.get(0);
        if (!"CONFIRMED".equals(booking.status())) {
            return false;
        }

        Integer alreadyAccrued = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM point_history
                WHERE booking_id = ? AND type = ?
                """, Integer.class, bookingId, MemberPointService.TYPE_BOOKING_EARN);
        if (alreadyAccrued != null && alreadyAccrued > 0) {
            return false;
        }

        Integer performanceEnded = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM performance_schedule
                WHERE schedule_id = ? AND end_at <= NOW(3)
                """, Integer.class, booking.scheduleId());
        if (performanceEnded == null || performanceEnded == 0) {
            return false;
        }

        List<PaymentAmount> payments = jdbcTemplate.query("""
                SELECT amount, refund_amount
                FROM payment
                WHERE booking_id = ? AND status IN ('PAID', 'REFUNDED')
                ORDER BY payment_id
                FOR UPDATE
                """, (rs, rowNum) -> new PaymentAmount(
                rs.getBigDecimal("amount"), rs.getBigDecimal("refund_amount")), bookingId);

        BigDecimal netPaid = payments.stream()
                .map(payment -> payment.amount().subtract(payment.refundAmount()).max(BigDecimal.ZERO))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long points = netPaid.multiply(ACCRUAL_RATE).setScale(0, RoundingMode.DOWN).longValueExact();
        return memberPointService.earnForBooking(
                booking.memberId(), bookingId, points, "관람 완료 예매 결제액의 2% 적립");
    }

    private record BookingRef(Long memberId, Long scheduleId, String status) { }

    private record PaymentAmount(BigDecimal amount, BigDecimal refundAmount) { }
}
