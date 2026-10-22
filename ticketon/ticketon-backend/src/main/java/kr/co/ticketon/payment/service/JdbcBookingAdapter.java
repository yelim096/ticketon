package kr.co.ticketon.payment.service;

import java.math.BigDecimal;
import java.util.List;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Bridges payment and ticket operations to the booking tables. */
@Repository
public class JdbcBookingAdapter implements BookingPort {

    private final JdbcTemplate jdbcTemplate;

    public JdbcBookingAdapter(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public BigDecimal getPayableAmount(Long bookingId, Long memberId) {
        try {
            return jdbcTemplate.queryForObject(
                    "SELECT final_amount FROM booking WHERE booking_id = ? AND member_id = ? AND status = 'PENDING'",
                    BigDecimal.class,
                    bookingId,
                    memberId);
        } catch (EmptyResultDataAccessException exception) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_PAYABLE);
        }
    }

    @Override
    public boolean isOwner(Long bookingId, Long memberId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM booking WHERE booking_id = ? AND member_id = ?",
                Integer.class,
                bookingId,
                memberId);
        return count != null && count > 0;
    }

    @Override
    public void markPaid(Long bookingId) {
        int updated = jdbcTemplate.update(
                "UPDATE booking SET status = 'CONFIRMED' WHERE booking_id = ? AND status = 'PENDING'",
                bookingId);
        if (updated != 1) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_PAYABLE);
        }

        jdbcTemplate.update("""
                UPDATE schedule_seat ss
                JOIN booking_seat bs ON bs.schedule_seat_id = ss.schedule_seat_id
                SET ss.status = 'BOOKED'
                WHERE bs.booking_id = ?
                """, bookingId);
    }

    @Override
    public List<Long> getBookingSeatIds(Long bookingId) {
        return jdbcTemplate.queryForList(
                "SELECT booking_seat_id FROM booking_seat WHERE booking_id = ?",
                Long.class,
                bookingId);
    }

    @Override
    public List<Long> getPaidBookingSeatIdsByMember(Long memberId) {
        return jdbcTemplate.queryForList("""
                SELECT bs.booking_seat_id
                FROM booking_seat bs
                JOIN booking b ON b.booking_id = bs.booking_id
                WHERE b.member_id = ? AND b.status = 'CONFIRMED'
                """, Long.class, memberId);
    }
}
