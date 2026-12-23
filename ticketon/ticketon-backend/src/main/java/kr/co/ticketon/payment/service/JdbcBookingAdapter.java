package kr.co.ticketon.payment.service;

import kr.co.ticketon.payment.dto.PaymentSummaryResponse;
import kr.co.ticketon.payment.dto.PaymentSummarySeat;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.LinkedHashMap;
import java.util.Map;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.member.service.MemberPointService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcBookingAdapter implements BookingPort {

    private static final Logger log = LoggerFactory.getLogger(JdbcBookingAdapter.class);

    private static final DateTimeFormatter START_AT_FORMAT =
            DateTimeFormatter.ofPattern("yyyy.MM.dd (E) HH:mm", Locale.KOREAN);

    private static final ZoneId SEOUL_ZONE = ZoneId.of("Asia/Seoul");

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
    public BigDecimal preparePaymentAmount(
            Long bookingId,
            Long memberId,
            Long memberCouponId,
            Long requestedPoints
    ) {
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
        long balance = Math.max(0L, (Long) row[2]);

        BigDecimal couponDiscount = BigDecimal.ZERO;

        if (memberCouponId != null) {
            var couponRows = jdbcTemplate.query("""
                    SELECT
                        mc.coupon_id,
                        mc.status AS member_coupon_status,
                        mc.booking_id,
                        c.status AS coupon_status,
                        c.discount_type,
                        c.discount_value,
                        c.min_order_amount,
                        c.max_discount_amount,
                        c.valid_from,
                        c.valid_until,
                        e.start_at AS event_start_at,
                        e.end_at AS event_end_at
                    FROM member_coupon mc
                    JOIN coupon c ON c.coupon_id = mc.coupon_id
                    LEFT JOIN `event` e ON e.event_id = c.event_id
                    WHERE mc.member_coupon_id = ?
                      AND mc.member_id = ?
                    FOR UPDATE
                    """, (rs, rowNum) -> {
                Long reservedBookingId = rs.getObject("booking_id", Long.class);

                return new Object[] {
                        rs.getLong("coupon_id"),
                        rs.getString("member_coupon_status"),
                        reservedBookingId,
                        rs.getString("coupon_status"),
                        rs.getString("discount_type"),
                        rs.getBigDecimal("discount_value"),
                        rs.getBigDecimal("min_order_amount"),
                        rs.getBigDecimal("max_discount_amount"),
                        rs.getTimestamp("valid_from"),
                        rs.getTimestamp("valid_until"),
                        rs.getTimestamp("event_start_at"),
                        rs.getTimestamp("event_end_at")
                };
            }, memberCouponId, memberId);

            if (couponRows.isEmpty()) {
                throw new BusinessException(ErrorCode.INVALID_INPUT);
            }

            Object[] coupon = couponRows.get(0);

            String memberCouponStatus = (String) coupon[1];
            Long reservedBookingId = (Long) coupon[2];
            String couponStatus = (String) coupon[3];
            String discountType = (String) coupon[4];

            BigDecimal discountValue = nz((BigDecimal) coupon[5]);
            BigDecimal minOrderAmount = nz((BigDecimal) coupon[6]);
            BigDecimal maxDiscountAmount = (BigDecimal) coupon[7];

            Timestamp validFromTimestamp = (Timestamp) coupon[8];
            Timestamp validUntilTimestamp = (Timestamp) coupon[9];
            Timestamp eventStartTimestamp = (Timestamp) coupon[10];
            Timestamp eventEndTimestamp = (Timestamp) coupon[11];

            LocalDateTime now = LocalDateTime.now(SEOUL_ZONE);

            boolean alreadyReservedByThisBooking =
                    "RESERVED".equals(memberCouponStatus)
                            && bookingId.equals(reservedBookingId);

            if (!"AVAILABLE".equals(memberCouponStatus) && !alreadyReservedByThisBooking) {
                throw new BusinessException(ErrorCode.DATA_CONFLICT);
            }

            if (!"ACTIVE".equals(couponStatus)) {
                throw new BusinessException(ErrorCode.INVALID_INPUT);
            }

            LocalDateTime validFrom = toLocalDateTime(validFromTimestamp);
            LocalDateTime validUntil = toLocalDateTime(validUntilTimestamp);

            if (validFrom != null && now.isBefore(validFrom)) {
                throw new BusinessException(ErrorCode.INVALID_INPUT);
            }

            if (validUntil != null && now.isAfter(validUntil)) {
                throw new BusinessException(ErrorCode.INVALID_INPUT);
            }

            LocalDateTime eventStart = toLocalDateTime(eventStartTimestamp);
            LocalDateTime eventEnd = toLocalDateTime(eventEndTimestamp);

            if (eventStart != null && now.isBefore(eventStart)) {
                throw new BusinessException(ErrorCode.INVALID_INPUT);
            }

            if (eventEnd != null && now.isAfter(eventEnd)) {
                throw new BusinessException(ErrorCode.INVALID_INPUT);
            }

            if (total.compareTo(minOrderAmount) < 0) {
                throw new BusinessException(ErrorCode.INVALID_INPUT);
            }

            if ("FIXED".equals(discountType)) {
                couponDiscount = discountValue.min(total);

            } else if ("RATE".equals(discountType)) {
                couponDiscount = total.multiply(discountValue)
                        .divide(BigDecimal.valueOf(100), 0, RoundingMode.DOWN);

                if (maxDiscountAmount != null
                        && couponDiscount.compareTo(maxDiscountAmount) > 0) {
                    couponDiscount = maxDiscountAmount;
                }

                couponDiscount = couponDiscount.min(total);

            } else {
                throw new BusinessException(ErrorCode.INVALID_INPUT);
            }

            if (discountValue.compareTo(BigDecimal.ZERO) <= 0
                    || couponDiscount.compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException(ErrorCode.INVALID_INPUT);
            }

            jdbcTemplate.update("""
                    UPDATE member_coupon
                    SET status = 'AVAILABLE',
                        booking_id = NULL,
                        used_at = NULL
                    WHERE booking_id = ?
                      AND status = 'RESERVED'
                      AND member_coupon_id <> ?
                    """, bookingId, memberCouponId);

            if (!alreadyReservedByThisBooking) {
                int reserved = jdbcTemplate.update("""
                        UPDATE member_coupon
                        SET status = 'RESERVED',
                            booking_id = ?,
                            used_at = NULL
                        WHERE member_coupon_id = ?
                          AND member_id = ?
                          AND status = 'AVAILABLE'
                        """, bookingId, memberCouponId, memberId);

                if (reserved != 1) {
                    throw new BusinessException(ErrorCode.DATA_CONFLICT);
                }
            }

        } else {
            jdbcTemplate.update("""
                    UPDATE member_coupon
                    SET status = 'AVAILABLE',
                        booking_id = NULL,
                        used_at = NULL
                    WHERE booking_id = ?
                      AND status = 'RESERVED'
                    """, bookingId);
        }

        BigDecimal beforePoints = total.subtract(couponDiscount)
                .max(BigDecimal.ZERO);

        long maxPoints = Math.min(balance, beforePoints.longValue());
        long points = requestedPoints == null
                ? maxPoints
                : Math.min(Math.max(0L, requestedPoints), maxPoints);

        BigDecimal finalAmount = beforePoints
                .subtract(BigDecimal.valueOf(points))
                .max(BigDecimal.ZERO);

        int updated = jdbcTemplate.update("""
                UPDATE booking
                SET coupon_discount = ?,
                    point_used = ?,
                    final_amount = ?,
                    updated_at = NOW()
                WHERE booking_id = ?
                  AND member_id = ?
                  AND status = 'PENDING'
                """, couponDiscount, points, finalAmount, bookingId, memberId);

        if (updated != 1) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_PAYABLE);
        }

        return finalAmount;
    }

    @Override
    public PaymentSummaryResponse getPaymentSummary(Long bookingId, Long memberId) {

        var header = jdbcTemplate.query("""
                SELECT b.booking_number, b.total_amount, b.coupon_discount, b.point_used, b.final_amount,
                       b.payment_due_at, b.schedule_id, p.prfnm, v.fcltynm, ps.start_at,
                       m.nickname, m.email, m.phone,
                       m.point_balance,
                       (
                           SELECT pi.image_url
                           FROM performance_image pi
                           WHERE pi.mt20id = p.mt20id
                             AND pi.image_type = 'POSTER'
                           ORDER BY pi.display_order ASC, pi.image_id ASC
                           LIMIT 1
                       ) AS poster_url
                FROM booking b
                JOIN performance_schedule ps ON ps.schedule_id = b.schedule_id
                JOIN performance p ON p.mt20id = ps.performance_id
                JOIN venue v ON v.mt10id = ps.venue_id
                JOIN member m ON m.member_id = b.member_id
                WHERE b.booking_id = ? AND b.member_id = ? AND b.status = 'PENDING'
                """, (rs, rowNum) -> {
            Timestamp startAt = rs.getTimestamp("start_at");
            Timestamp dueAt = rs.getTimestamp("payment_due_at");

            return new Object[] {
                    rs.getString("booking_number"),
                    rs.getString("prfnm"),
                    rs.getString("fcltynm"),
                    startAt == null ? "" : startAt.toLocalDateTime().format(START_AT_FORMAT),
                    nz(rs.getBigDecimal("total_amount")),
                    nz(rs.getBigDecimal("coupon_discount")),
                    nz(rs.getBigDecimal("final_amount")),
                    dueAt == null ? null : dueAt.toLocalDateTime(),
                    rs.getString("nickname"),
                    rs.getString("email"),
                    rs.getLong("point_balance"),
                    nz(rs.getBigDecimal("point_used")).longValue(),
                    rs.getString("poster_url"),
                    rs.getLong("schedule_id"),
                    rs.getString("phone")


            };
        }, bookingId, memberId);

        if (header.isEmpty()) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_PAYABLE);
        }

        Object[] h = header.get(0);

        /*
         * 쿠폰 조회 정책
         *
         * AVAILABLE:
         *   사용 가능한 쿠폰
         *
         * RESERVED + 현재 bookingId:
         *   현재 예매에서 이미 예약한 쿠폰
         *
         * RESERVED + 다른 PENDING 예매:
         *   다른 예매에서 사용 중인 쿠폰
         *
         * 다른 회원의 예매 정보는 JOIN 조건에서 차단한다.
         */
        List<Object> availableCoupons = jdbcTemplate.query("""
                SELECT
                    mc.member_coupon_id,
                    c.coupon_id,
                    c.name,
                    c.description,
                    c.discount_type,
                    c.discount_value,
                    c.min_order_amount,
                    c.max_discount_amount,
                    c.valid_from,
                    c.valid_until,
                    mc.status AS member_coupon_status,
                    mc.booking_id AS reserved_booking_id,
                    rb.booking_number AS reserved_booking_number,
                    rp.prfnm AS reserved_performance_title,
                    rb.payment_due_at AS reserved_payment_due_at,
                    rb.status AS reserved_booking_status
                FROM member_coupon mc
                JOIN coupon c ON c.coupon_id = mc.coupon_id
                LEFT JOIN booking rb
                    ON rb.booking_id = mc.booking_id
                   AND rb.member_id = mc.member_id
                LEFT JOIN performance_schedule rps
                    ON rps.schedule_id = rb.schedule_id
                LEFT JOIN performance rp
                    ON rp.mt20id = rps.performance_id
                WHERE mc.member_id = ?
                  AND c.status = 'ACTIVE'
                  AND (
                      (
                          mc.status = 'AVAILABLE'
                          AND c.valid_from <= NOW(3)
                          AND c.valid_until >= NOW(3)
                          AND (
                              c.event_id IS NULL
                              OR EXISTS (
                                  SELECT 1
                                  FROM `event` e
                                  WHERE e.event_id = c.event_id
                                    AND e.start_at <= NOW(3)
                                    AND e.end_at >= NOW(3)
                              )
                          )
                      )
                      OR (
                          mc.status = 'RESERVED'
                          AND (
                              mc.booking_id = ?
                              OR rb.status = 'PENDING'
                          )
                      )
                  )
                ORDER BY mc.issued_at DESC
                """, (rs, rowNum) -> {
            Map<String, Object> coupon = new LinkedHashMap<>();

            Long reservedBookingId =
                    rs.getObject("reserved_booking_id", Long.class);

            String status = rs.getString("member_coupon_status");

            boolean reservedByThisBooking =
                    "RESERVED".equals(status)
                            && bookingId.equals(reservedBookingId);

            boolean selectable =
                    "AVAILABLE".equals(status) || reservedByThisBooking;

            coupon.put("id", rs.getLong("member_coupon_id"));
            coupon.put("memberCouponId", rs.getLong("member_coupon_id"));
            coupon.put("couponId", rs.getLong("coupon_id"));
            coupon.put("name", rs.getString("name"));
            coupon.put("description", rs.getString("description"));
            coupon.put("discountType", rs.getString("discount_type"));
            coupon.put("discountValue", rs.getBigDecimal("discount_value"));
            coupon.put("minOrderAmount", rs.getBigDecimal("min_order_amount"));
            coupon.put("maxDiscountAmount", rs.getBigDecimal("max_discount_amount"));
            coupon.put("validFrom", rs.getTimestamp("valid_from"));
            coupon.put("validUntil", rs.getTimestamp("valid_until"));

            coupon.put("status", status);
            coupon.put("isSelectable", selectable);

            coupon.put("reservedBookingId", reservedBookingId);
            coupon.put("reservedBookingNumber",
                    rs.getString("reserved_booking_number"));
            coupon.put("reservedPerformanceTitle",
                    rs.getString("reserved_performance_title"));
            coupon.put("reservedPaymentDueAt",
                    rs.getTimestamp("reserved_payment_due_at"));
            coupon.put("reservedBookingStatus",
                    rs.getString("reserved_booking_status"));

            return (Object) coupon;
        }, memberId, bookingId);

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

        List<PaymentSummarySeat> seatDetails = jdbcTemplate.query("""
                SELECT CONCAT_WS(' ',
                           vs.seat_grade,
                           NULLIF(vs.section, ''),
                           CASE WHEN vs.row_label = '' THEN NULL ELSE CONCAT(vs.row_label, '열') END,
                           CONCAT(vs.seat_number, '번')) AS seat_label,
                       bs.seat_price,
                       vs.is_wheelchair,
                       bs.ticket_type
                FROM booking_seat bs
                JOIN schedule_seat ss ON ss.schedule_seat_id = bs.schedule_seat_id
                JOIN venue_seat vs ON vs.venue_seat_id = ss.venue_seat_id
                WHERE bs.booking_id = ?
                ORDER BY vs.section, vs.row_label, LENGTH(vs.seat_number), vs.seat_number
                """, (rs, rowNum) -> new PaymentSummarySeat(
                rs.getString("seat_label"),
                nz(rs.getBigDecimal("seat_price")),
                rs.getBoolean("is_wheelchair"),
                rs.getString("ticket_type")
        ), bookingId);

        return new PaymentSummaryResponse(
                bookingId,
                (String) h[0],
                (String) h[1],
                (String) h[3],
                (String) h[2],
                seats,
                (BigDecimal) h[4],
                (BigDecimal) h[5],
                BigDecimal.ZERO,
                (BigDecimal) h[6],
                (LocalDateTime) h[7],
                Math.max(0L, (Long) h[10]),
                (Long) h[11],
                availableCoupons,
                (String) h[8],
                (String) h[9],
                (String) h[12],
                (Long) h[13],
                seatDetails,
                (String) h[14],
                (String) h[12]);
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static LocalDateTime toLocalDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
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
    public boolean isPaymentExpired(Long bookingId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM booking
                WHERE booking_id = ?
                  AND payment_due_at IS NOT NULL
                  AND payment_due_at < NOW()
                """, Integer.class, bookingId);
        return count != null && count > 0;
    }

    @Override
    public boolean markPaid(Long bookingId) {
        var bookingRows = jdbcTemplate.query("""
                SELECT member_id, point_used, coupon_discount
                FROM booking
                WHERE booking_id = ? AND status = 'PENDING'
                FOR UPDATE
                """, (rs, rowNum) -> new Object[] {
                rs.getLong("member_id"),
                nz(rs.getBigDecimal("point_used")),
                nz(rs.getBigDecimal("coupon_discount"))
        }, bookingId);

        if (bookingRows.isEmpty()) return false;

        Object[] booking = bookingRows.get(0);
        long memberId = (Long) booking[0];
        long points = ((BigDecimal) booking[1]).longValue();
        BigDecimal couponDiscount = (BigDecimal) booking[2];

        if (points > 0) {
            int deducted = jdbcTemplate.update("""
                    UPDATE member
                    SET point_balance = point_balance - ?, updated_at = NOW()
                    WHERE member_id = ? AND point_balance >= ?
                    """, points, memberId, points);

            if (deducted != 1) return false;
        }

        int updated = jdbcTemplate.update(
                "UPDATE booking SET status = 'CONFIRMED' WHERE booking_id = ? AND status = 'PENDING'",
                bookingId);

        if (updated != 1) return false;

        // 잔액은 위에서 이미 차감했으므로 이력(USE)만 남긴다. 확정에 실패한 예매의 이력이 남지 않게 확정 뒤에 호출한다
        if (points > 0) {
            memberPointService.recordUse(memberId, bookingId, points, "예매 결제 포인트 사용");
        }

        if (couponDiscount.compareTo(BigDecimal.ZERO) > 0) {
            int used = jdbcTemplate.update("""
                    UPDATE member_coupon
                    SET status = 'USED',
                        used_at = NOW()
                    WHERE booking_id = ?
                      AND status = 'RESERVED'
                    """, bookingId);

            if (used != 1) {
                throw new BusinessException(ErrorCode.DATA_CONFLICT);
            }
        }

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
                rs.getLong("member_id"),
                nz(rs.getBigDecimal("point_used")).longValue()
        }, bookingId);

        if (!rows.isEmpty()) {
            // 잔액 복구 + 이력(REFUND)을 함께 남긴다. 같은 예매는 두 번 복구하지 않는다 (재시도·중복 호출 안전)
            memberPointService.restore(rows.get(0)[0], bookingId, rows.get(0)[1], "예매 취소 포인트 복구");
        }

        int restored = jdbcTemplate.update("""
            UPDATE member_coupon
            SET status = 'AVAILABLE',
                booking_id = NULL,
                used_at = NULL
            WHERE booking_id = ?
              AND status = 'USED'
            """, bookingId);

        log.info("[쿠폰 반환 확인] bookingId={}, 변경된 쿠폰 수={}", bookingId, restored);
    }

    @Override
    public void releaseReservedCoupon(Long bookingId) {
        jdbcTemplate.update("""
            UPDATE member_coupon
            SET status = 'AVAILABLE',
                booking_id = NULL,
                used_at = NULL
            WHERE booking_id = ?
              AND status = 'RESERVED'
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
