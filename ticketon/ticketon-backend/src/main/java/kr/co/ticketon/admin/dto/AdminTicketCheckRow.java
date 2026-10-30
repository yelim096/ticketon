package kr.co.ticketon.admin.dto;

import java.time.LocalDateTime;

import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.ticket.entity.TicketStatus;

/*
 * 검표 조회 한 줄 (티켓 + 예매 + 회원 + 회차 + 공연 + 공연장 + 좌석).
 * JPQL "select new ..."로 만들어진다 → 파라미터 순서·타입 주의 (AdminTicketRepository.CHECK_SELECT 와 같은 순서)
 */
public record AdminTicketCheckRow(
        Long ticketId,
        String ticketNumber,
        TicketStatus ticketStatus,
        LocalDateTime usedAt,
        Long bookingId,
        String bookingNumber,
        BookingStatus bookingStatus,
        String memberLoginId,
        String memberNickname,
        String performanceTitle,
        Long scheduleId,
        LocalDateTime startAt,
        String scheduleStatus,
        String venueName,
        Integer floor,
        String section,
        String rowLabel,
        String seatNumber,
        String seatGrade,
        boolean wheelchair
) {
}