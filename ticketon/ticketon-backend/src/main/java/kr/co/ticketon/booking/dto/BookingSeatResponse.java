package kr.co.ticketon.booking.dto;

import java.math.BigDecimal;

import kr.co.ticketon.booking.entity.BookingSeat;
import kr.co.ticketon.seat.pricing.TicketType;

public record BookingSeatResponse(
        Long bookingSeatId,
        Long scheduleSeatId,
        String seatGrade,
        BigDecimal seatPrice,
        TicketType ticketType
) {
    public static BookingSeatResponse from(BookingSeat bookingSeat) {
        return new BookingSeatResponse(
                bookingSeat.getBookingSeatId(),
                bookingSeat.getScheduleSeat().getScheduleSeatId(),
                bookingSeat.getSeatGrade(),
                bookingSeat.getSeatPrice(),
                bookingSeat.getTicketType()
        );
    }
}
