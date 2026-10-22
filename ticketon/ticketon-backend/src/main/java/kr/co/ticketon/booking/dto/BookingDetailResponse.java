package kr.co.ticketon.booking.dto;

import java.util.List;

import kr.co.ticketon.booking.entity.Booking;

public record BookingDetailResponse(
        BookingResponse booking,
        List<BookingSeatResponse> seats
) {
    public static BookingDetailResponse from(
            Booking booking,
            List<BookingSeatResponse> seats
    ) {
        return new BookingDetailResponse(
                BookingResponse.from(booking),
                seats
        );
    }
}
