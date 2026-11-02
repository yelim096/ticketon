package kr.co.ticketon.payment.service;

import kr.co.ticketon.payment.dto.PaymentSummaryResponse;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.List;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.member.service.MemberPointService;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Bridges payment and ticket operations to the booking tables. */
@Repository
public class JdbcBookingAdapter implements BookingPort {

    private static final DateTimeFormatter START_AT_FORMAT =
            DateTimeFormatter.ofPattern("yyyy.MM.dd (E) HH:mm", Locale.KOREAN);

    private final JdbcTemplate jdbcTemplate;
    // 포인트 사용·복구 이력(point_history) — 마이페이지 포인트 내역에 보이도록
    private final MemberPointService memberPointService;

    public JdbcBookingAdapter(JdbcTemplate jdbcTemplate, MemberPointService memberPointService) {
        this.jdbcTemplate = jdbcTemplate;
        this.memberPointService = memberPointService;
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
    public BigDecimal preparePaymentAmount(Long bookingId, Long memberId, Long requestedPoints) {
        var rows = jdbcTemplate.query("""
                SELECT b.total_amount, b.coupon_discount, m.point_balance
                FROM booking b
                JOIN member m ON m.member_id = b.member_id
                WHERE b.booking_id = ? AND b.member_id = ? AND b.status = 'PENDING'
                FOR UPDATE
                """, (rs, rowNum) -> new Object[] {
                nz(rs.getBigDecimal("total_amount")),
                nz(rs.getBigDecimal("coupon_discount")),
                rs.getLong("point_balance")
        }, bookingId, memberId);
        if (rows.isEmpty()) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_PAYABLE);
        }

        Object[] row = rows.get(0);
        BigDecimal total = (BigDecimal) row[0];
        BigDecimal couponDiscount = (BigDecimal) row[1];
        long balance = Math.max(0L, (Long) row[2]);
        BigDecimal beforePoints = total.subtract(couponDiscount).max(BigDecimal.ZERO);
        long points;
        if (requestedPoints == null) {
            points = Math.min(balance, beforePoints.longValue()); // 전액 사용
        } else {
            if (requestedPoints < 0) {
                throw new BusinessException(ErrorCode.INVALID_INPUT);
            }
            if (requestedPoints > balance) {
                throw new BusinessException(ErrorCode.POINT_NOT_ENOUGH);
            }
            points = Math.min(requestedPoints, beforePoints.longValue()); // 결제할 금액보다 많이 쓰지 않는다
        }
        BigDecimal finalAmount = beforePoints.subtract(BigDecimal.valueOf(points)).max(BigDecimal.ZERO);

        int updated = jdbcTemplate.update("""
                UPDATE booking
                SET point_used = ?, final_amount = ?, updated_at = NOW()
                WHERE booking_id = ? AND member_id = ? AND status = 'PENDING'
                """, points, finalAmount, bookingId, memberId);
        if (updated != 1) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_PAYABLE);
        }
        return finalAmount;
    }

    @Override
    public PaymentSummaryResponse getPaymentSummary(Long bookingId, Long memberId) {
        // 본인 예매 + 결제 대기(PENDING)만 조회한다. 아니면 getPayableAmount 와 같은 예외로 처리(존재 여부 노출 방지).
        var header = jdbcTemplate.query("""
                SELECT b.booking_number, b.total_amount, b.coupon_discount, b.point_used, b.final_amount,
                       b.payment_due_at, p.prfnm, v.fcltynm, ps.start_at, m.nickname, m.email,
                       m.point_balance
                FROM booking b
                JOIN performance_schedule ps ON ps.schedule_id = b.schedule_id
                JOIN performance p ON p.mt20id = ps.performance_id
                JOIN venue v ON v.mt10id = ps.venue_id
                JOIN member m ON m.member_id = b.member_id
                WHERE b.booking_id = ? AND b.member_id = ? AND b.status = 'PENDING'
                """, (rs, rowNum) -> {
            Timestamp startAt = rs.getTimestamp("start_at");
            Timestamp dueAt = rs.getTimestamp("payment_due_at");
            BigDecimal discount = nz(rs.getBigDecimal("coupon_discount")).add(nz(rs.getBigDecimal("point_used")));
            return new Object[] {
                    rs.getString("booking_number"), rs.getString("prfnm"), rs.getString("fcltynm"),
                    startAt == null ? "" : startAt.toLocalDateTime().format(START_AT_FORMAT),
                    nz(rs.getBigDecimal("total_amount")), nz(rs.getBigDecimal("coupon_discount")), nz(rs.getBigDecimal("final_amount")),
                    dueAt == null ? null : dueAt.toLocalDateTime(),
                    rs.getString("nickname"), rs.getString("email"),
                    rs.getLong("point_balance"), nz(rs.getBigDecimal("point_used")).longValue()
            };
        }, bookingId, memberId);
        if (header.isEmpty()) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_PAYABLE);
        }
        Object[] h = header.get(0);

        // 좌석 표기: "등급 구역 열 번호" (구역·열이 비어 있으면 생략)
        List<String> seats = jdbcTemplate.queryForList("""
                SELECT CONCAT_WS(' ',
                           vs.seat_grade,
                           NULLIF(vs.section, ''),
                           CASE WHEN vs.row_label = '' THEN NULL ELSE CONCAT(vs.row_label, '열') END,
                           CONCAT(vs.seat_number, '번'))
                FROM booking_seat bs
                JOIN schedule_seat ss ON ss.schedule_seat_id = bs.schedule_seat_id
                JOIN venue_seat vs ON vs.venue_seat_id = ss.venue_seat_id
                WHERE bs.booking_id = ?
                ORDER BY vs.section, vs.row_label, LENGTH(vs.seat_number), vs.seat_number
                """, String.class, bookingId);

        return new PaymentSummaryResponse(
                bookingId, (String) h[0], (String) h[1], (String) h[3], (String) h[2], seats,
                (BigDecimal) h[4], (BigDecimal) h[5], BigDecimal.ZERO, (BigDecimal) h[6],
                (java.time.LocalDateTime) h[7], Math.max(0L, (Long) h[10]), (Long) h[11],
                List.of(), (String) h[8], (String) h[9]);
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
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
    public boolean markPaid(Long bookingId) {
        var bookingRows = jdbcTemplate.query("""
                SELECT member_id, point_used
                FROM booking
                WHERE booking_id = ? AND status = 'PENDING'
                FOR UPDATE
                """, (rs, rowNum) -> new Object[] {
                rs.getLong("member_id"), nz(rs.getBigDecimal("point_used"))
        }, bookingId);
        if (bookingRows.isEmpty()) return false;

        Object[] booking = bookingRows.get(0);
        long memberId = (Long) booking[0];
        long points = ((BigDecimal) booking[1]).longValue();
        if (points > 0) {
            int deducted = jdbcTemplate.update("""
                    UPDATE member
                    SET point_balance = point_balance - ?, updated_at = NOW()
                    WHERE member_id = ? AND point_balance >= ?
                    """, points, memberId, points);
            if (deducted != 1) return false;
            memberPointService.recordUse(memberId, bookingId, points, "예매 결제 포인트 사용");
        }

        int updated = jdbcTemplate.update(
                "UPDATE booking SET status = 'CONFIRMED' WHERE booking_id = ? AND status = 'PENDING'",
                bookingId);
        if (updated != 1) return false;

        jdbcTemplate.update("""
                UPDATE schedule_seat ss
                JOIN booking_seat bs ON bs.schedule_seat_id = ss.schedule_seat_id
                SET ss.status = 'BOOKED'
                WHERE bs.booking_id = ?
                """, bookingId);
        return true;
    }

    @Override
    public void restoreUsedPoints(Long bookingId) {
        var rows = jdbcTemplate.query("""
                SELECT member_id, point_used
                FROM booking
                WHERE booking_id = ? AND status = 'CONFIRMED' AND point_used > 0
                """, (rs, rowNum) -> new long[] {
                rs.getLong("member_id"), nz(rs.getBigDecimal("point_used")).longValue()
        }, bookingId);
        if (rows.isEmpty()) return;
        // 잔액 복구 + 이력(REFUND)을 함께 남긴다. 같은 예매는 두 번 복구하지 않는다 (재시도·중복 호출 안전)
        memberPointService.restore(rows.get(0)[0], bookingId, rows.get(0)[1], "예매 취소 포인트 복구");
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
