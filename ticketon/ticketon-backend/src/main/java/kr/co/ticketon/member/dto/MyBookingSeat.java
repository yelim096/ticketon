package kr.co.ticketon.member.dto;

import java.math.BigDecimal;

/**
 * 마이페이지 예매 상세의 좌석 한 줄 (+ 그 좌석으로 발급된 티켓).
 * seatLabel 은 내 티켓 화면(TicketService)과 같은 형식: "A구역 F열 5번"
 * 티켓은 결제 확정 후에만 있으므로 ticketId·ticketNumber·ticketStatus 는 없을 수 있다(null).
 */
public record MyBookingSeat(
        Long bookingSeatId,
        Long scheduleSeatId,
        Integer floor,
        String seatLabel,
        String seatGrade,
        String ticketType,
        BigDecimal seatPrice,
        Long ticketId,
        String ticketNumber,
        String ticketStatus
) {
}
