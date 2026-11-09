package kr.co.ticketon.ticket.service;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.payment.service.BookingPort;
import kr.co.ticketon.ticket.dto.TicketResponse;
import kr.co.ticketon.ticket.entity.Ticket;
import kr.co.ticketon.ticket.repository.TicketRepository;
import java.util.List;
import java.sql.ResultSet;
import java.sql.SQLException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.beans.factory.annotation.Autowired;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TicketService {

    private final TicketRepository ticketRepository;
    // Kept in the constructor for existing service callers; list/detail reads use the enriched query below.
    private final BookingPort bookingPort;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private static final String TICKET_DETAILS_SQL = """
            SELECT t.ticket_id, t.ticket_number, t.qr_token, t.status, t.issued_at, t.used_at,
                   b.booking_number, p.prfnm AS performance_title, ps.start_at, v.fcltynm AS venue_name,
                   CONCAT_WS(' ', NULLIF(vs.section, ''),
                       CASE WHEN vs.row_label = '' THEN NULL ELSE CONCAT(vs.row_label, '열') END,
                       CONCAT(vs.seat_number, '번')) AS seat_label,
                   bs.seat_grade, b.status AS booking_status, vs.is_wheelchair,
                   bs.ticket_type
            FROM ticket t
            JOIN booking_seat bs ON bs.booking_seat_id = t.booking_seat_id
            JOIN booking b ON b.booking_id = bs.booking_id
            JOIN schedule_seat ss ON ss.schedule_seat_id = bs.schedule_seat_id
            JOIN performance_schedule ps ON ps.schedule_id = ss.schedule_id
            JOIN performance p ON p.mt20id = ps.performance_id
            JOIN venue v ON v.mt10id = ps.venue_id
            JOIN venue_seat vs ON vs.venue_seat_id = ss.venue_seat_id
            """;

    private static final RowMapper<TicketResponse> TICKET_ROW_MAPPER = (rs, rowNum) -> mapTicket(rs);

    /** 좌석 1개당 티켓 1장. 중복 발급 방지(결제 재시도 대비). */
    @Transactional
    public void issueTickets(List<Long> bookingSeatIds) {
        for (Long id : bookingSeatIds) {
            if (!ticketRepository.existsByBookingSeatId(id)) {
                Ticket ticket = Ticket.issue(id);
                // 티켓 번호가 겹치면 유일 제약 위반으로 결제 트랜잭션 전체가 롤백되므로 미리 확인하고 다시 만든다.
                for (int i = 0; i < 5 && ticketRepository.existsByTicketNumber(ticket.getTicketNumber()); i++) {
                    ticket = Ticket.issue(id);
                }
                ticketRepository.save(ticket);
            }
        }
    }

    @Transactional
    public void cancelTickets(List<Long> bookingSeatIds) {
        ticketRepository.findByBookingSeatIdInForUpdate(bookingSeatIds).forEach(Ticket::cancel);
    }

    @Transactional(readOnly = true)
    public List<TicketResponse> findMyTickets(Long memberId) {
        return findMyTickets(memberId, null);
    }

    /** bookingId 가 있으면 해당 예매의 티켓만 조회한다. (결제 결과 화면용) */
    @Transactional(readOnly = true)
    public List<TicketResponse> findMyTickets(Long memberId, Long bookingId) {
        String bookingFilter = bookingId == null ? "" : " AND b.booking_id = ?";
        Object[] args = bookingId == null ? new Object[] {memberId} : new Object[] {memberId, bookingId};
        return jdbcTemplate.query(TICKET_DETAILS_SQL +
                        " WHERE b.member_id = ? AND b.status IN ('CONFIRMED', 'CANCELLED')" + bookingFilter
                        + " ORDER BY ps.start_at, t.ticket_id",
                TICKET_ROW_MAPPER, args);
    }

    @Transactional(readOnly = true)
    public TicketResponse findOne(Long ticketId, Long memberId) {
        List<TicketResponse> rows = jdbcTemplate.query(TICKET_DETAILS_SQL +
                        " WHERE t.ticket_id = ? AND b.member_id = ?",
                TICKET_ROW_MAPPER, ticketId, memberId);
        if (rows.isEmpty()) throw new BusinessException(ErrorCode.TICKET_NOT_FOUND);
        return rows.get(0);
    }

    private static TicketResponse mapTicket(ResultSet rs) throws SQLException {
        return new TicketResponse(
                rs.getLong("ticket_id"), rs.getString("ticket_number"), rs.getString("qr_token"),
                rs.getString("status"), rs.getTimestamp("issued_at").toLocalDateTime(),
                rs.getTimestamp("used_at") == null ? null : rs.getTimestamp("used_at").toLocalDateTime(),
                rs.getString("booking_number"), rs.getString("performance_title"),
                rs.getTimestamp("start_at").toLocalDateTime(), rs.getString("venue_name"),
                rs.getString("seat_label"), rs.getString("seat_grade"), rs.getString("booking_status"),
                rs.getBoolean("is_wheelchair"), rs.getString("ticket_type"));
    }

    /** 현장 입장 처리(관리자/스태프용, 5번과 협의) */
    @Transactional
    public void useByQr(String qrToken) {
        Ticket ticket = ticketRepository.findByQrToken(qrToken)
                .orElseThrow(() -> new BusinessException(ErrorCode.TICKET_NOT_FOUND));
        ticket.use();
    }

    @Transactional
    public TicketResponse verifyAndUseByQr(String qrToken) {
        Ticket ticket = ticketRepository.findByQrToken(qrToken)
                .orElseThrow(() -> new BusinessException(ErrorCode.TICKET_NOT_FOUND));
        ticket.use();
        return TicketResponse.from(ticket);
    }
}
