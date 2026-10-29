package kr.co.ticketon.booking.dto;

import java.util.List;
import kr.co.ticketon.seat.pricing.TicketType;

public record CreateBookingRequest(
        List<Long> scheduleSeatIds,
        List<Item> items
) {
    public record Item(Long scheduleSeatId, TicketType ticketType) {}

    public List<Item> resolvedItems() {
        if (items != null && !items.isEmpty()) return items;
        if (scheduleSeatIds == null) return List.of();
        return scheduleSeatIds.stream()
                .map(id -> new Item(id, TicketType.GENERAL))
                .toList();
    }
}