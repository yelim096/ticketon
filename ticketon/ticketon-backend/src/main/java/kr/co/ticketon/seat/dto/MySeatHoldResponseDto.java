package kr.co.ticketon.seat.dto;

import kr.co.ticketon.seat.pricing.TicketType;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record MySeatHoldResponseDto(
        Long scheduleSeatId,
        Long scheduleId,
        Long venueSeatId,
        Integer floor,
        String section,
        String rowLabel,
        String seatNumber,
        String seatGrade,
        boolean isWheelchair,
        BigDecimal price,                 // 표시 가격(휠체어석은 50% 적용가)
        List<TicketOption> ticketOptions, // 선택 가능한 권종과 가격 (휠체어석은 1개)
        LocalDateTime holdExpiresAt,
        long remainingSeconds
) {
    public record TicketOption(TicketType type, String label, BigDecimal price) {}
}