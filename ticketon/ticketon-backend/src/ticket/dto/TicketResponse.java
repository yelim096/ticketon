package kr.co.ticketon.ticket.dto;

import kr.co.ticketon.ticket.entity.Ticket;
import java.time.LocalDateTime;

/** 내 티켓 목록과 상세에 사용하는 티켓 및 예매·공연·좌석 정보. */
public record TicketResponse(
        Long ticketId, String ticketNumber, String qrToken, String status,
        LocalDateTime issuedAt, LocalDateTime usedAt,
        String bookingNumber, String performanceTitle, LocalDateTime startAt,
        String venueName, String seatLabel, String seatGrade, String bookingStatus,
        boolean wheelchair, String ticketType) {

    public static TicketResponse from(Ticket t) {
        return new TicketResponse(t.getId(), t.getTicketNumber(), t.getQrToken(),
                t.getStatus().name(), t.getIssuedAt(), t.getUsedAt(), null, null, null, null, null, null, null, false, null);
    }
}
