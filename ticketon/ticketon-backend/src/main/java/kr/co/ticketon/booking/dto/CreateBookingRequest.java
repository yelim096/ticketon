package kr.co.ticketon.booking.dto;

import java.util.List;

public record CreateBookingRequest(
        List<Long> scheduleSeatIds
) {
}