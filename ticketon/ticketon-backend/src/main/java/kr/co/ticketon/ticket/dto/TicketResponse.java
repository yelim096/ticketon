package kr.co.ticketon.ticket.dto;

import kr.co.ticketon.ticket.entity.Ticket;
import java.time.LocalDateTime;

/** 목록/상세 공용. 공연명·좌석 정보 등은 booking/schedule 조회 결과와 합쳐서 채운다(TODO). */
public record TicketResponse(
        Long ticketId, String ticketNumber, String qrToken, String status,
        LocalDateTime issuedAt, LocalDateTime usedAt) {

    public static TicketResponse from(Ticket t) {
        return new TicketResponse(t.getId(), t.getTicketNumber(), t.getQrToken(),
                t.getStatus().name(), t.getIssuedAt(), t.getUsedAt());
    }
}
