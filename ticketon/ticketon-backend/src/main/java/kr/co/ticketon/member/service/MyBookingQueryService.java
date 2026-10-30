package kr.co.ticketon.member.service;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

import kr.co.ticketon.member.dto.MyBookingSeat;
import kr.co.ticketon.member.dto.MyBookingSummary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;

/**
 * 마이페이지용 예매 요약 조회 (읽기 전용).
 *
 * 예매 API(GET /api/bookings)는 회차 번호만 주고 공연명·공연일시·공연장은 주지 않아서,
 * 마이페이지 목록에 "예매번호"만 보였다. 예매 담당 코드는 건드리지 않고, 마이페이지에 필요한 값만
 * 한 번의 조회로 묶어서 내려준다. (예매 생성·취소·결제는 계속 booking·payment 패키지가 담당)
 */
@Service
@RequiredArgsConstructor
public class MyBookingQueryService {

    private static final String SELECT = """
            SELECT b.booking_id, b.booking_number, b.status, b.total_amount, b.coupon_discount, b.point_used,
                   b.final_amount, b.cancel_fee, b.payment_due_at, b.created_at,
                   p.mt20id, p.prfnm, ps.start_at, v.fcltynm,
                   (SELECT pi.image_url FROM performance_image pi
                     WHERE pi.mt20id = p.mt20id AND pi.image_type = 'POSTER'
                     ORDER BY pi.display_order LIMIT 1) AS poster,
                   (SELECT COUNT(*) FROM booking_seat bs WHERE bs.booking_id = b.booking_id) AS seat_count
            FROM booking b
            JOIN performance_schedule ps ON ps.schedule_id = b.schedule_id
            JOIN performance p ON p.mt20id = ps.performance_id
            LEFT JOIN venue v ON v.mt10id = ps.venue_id
            """;

    /** 예매 좌석 + 좌석 위치 + 발급된 티켓 (좌석 이름은 내 티켓 화면과 같은 규칙) */
    private static final String SEATS = """
            SELECT bs.booking_seat_id, bs.schedule_seat_id, vs.floor,
                   CONCAT_WS(' ', NULLIF(vs.section, ''),
                       CASE WHEN vs.row_label = '' THEN NULL ELSE CONCAT(vs.row_label, '열') END,
                       CONCAT(vs.seat_number, '번')) AS seat_label,
                   bs.seat_grade, bs.ticket_type, bs.seat_price,
                   t.ticket_id, t.ticket_number, t.status AS ticket_status
            FROM booking_seat bs
            JOIN booking b ON b.booking_id = bs.booking_id
            JOIN schedule_seat ss ON ss.schedule_seat_id = bs.schedule_seat_id
            JOIN venue_seat vs ON vs.venue_seat_id = ss.venue_seat_id
            LEFT JOIN ticket t ON t.booking_seat_id = bs.booking_seat_id
            WHERE b.member_id = ? AND b.booking_id = ?
            ORDER BY vs.floor, vs.section, vs.row_label, CAST(vs.seat_number AS UNSIGNED), vs.seat_number
            """;

    private final JdbcTemplate jdbcTemplate;

    /** 내 예매 목록 (최근 예매순) */
    @Transactional(readOnly = true)
    public List<MyBookingSummary> getMyBookings(Long memberId) {
        return jdbcTemplate.query(SELECT + " WHERE b.member_id = ? ORDER BY b.created_at DESC, b.booking_id DESC",
                this::toSummary, memberId);
    }

    /** 내 예매 한 건 (다른 회원의 예매는 없는 것으로 처리) */
    @Transactional(readOnly = true)
    public MyBookingSummary getMyBooking(Long memberId, Long bookingId) {
        List<MyBookingSummary> rows = jdbcTemplate.query(
                SELECT + " WHERE b.member_id = ? AND b.booking_id = ?", this::toSummary, memberId, bookingId);
        if (rows.isEmpty()) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return rows.get(0);
    }

    /** 내 예매의 좌석·티켓 (다른 회원의 예매는 없는 것으로 처리) */
    @Transactional(readOnly = true)
    public List<MyBookingSeat> getMyBookingSeats(Long memberId, Long bookingId) {
        getMyBooking(memberId, bookingId); // 내 예매가 아니면 NOT_FOUND
        return jdbcTemplate.query(SEATS, (rs, rowNum) -> {
            int floor = rs.getInt("floor");
            Integer floorOrNull = rs.wasNull() ? null : floor; // getInt 바로 뒤에 확인해야 NULL 여부가 맞다
            long ticketId = rs.getLong("ticket_id");
            Long ticketIdOrNull = rs.wasNull() ? null : ticketId;
            return new MyBookingSeat(
                    rs.getLong("booking_seat_id"),
                    rs.getLong("schedule_seat_id"),
                    floorOrNull,
                    rs.getString("seat_label"),
                    rs.getString("seat_grade"),
                    rs.getString("ticket_type"),
                    nz(rs.getBigDecimal("seat_price")),
                    ticketIdOrNull,
                    rs.getString("ticket_number"),
                    rs.getString("ticket_status"));
        }, memberId, bookingId);
    }

    private MyBookingSummary toSummary(ResultSet rs, int rowNum) throws SQLException {
        return new MyBookingSummary(
                rs.getLong("booking_id"),
                rs.getString("booking_number"),
                rs.getString("status"),
                nz(rs.getBigDecimal("total_amount")),
                nz(rs.getBigDecimal("coupon_discount")),
                nz(rs.getBigDecimal("point_used")),
                nz(rs.getBigDecimal("final_amount")),
                nz(rs.getBigDecimal("cancel_fee")),
                time(rs.getTimestamp("payment_due_at")),
                time(rs.getTimestamp("created_at")),
                rs.getString("mt20id"),
                rs.getString("prfnm"),
                time(rs.getTimestamp("start_at")),
                rs.getString("fcltynm"),
                rs.getString("poster"),
                rs.getInt("seat_count"));
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static LocalDateTime time(Timestamp value) {
        return value == null ? null : value.toLocalDateTime();
    }
}
