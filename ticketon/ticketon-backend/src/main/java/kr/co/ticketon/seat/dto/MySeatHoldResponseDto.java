package kr.co.ticketon.seat.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record MySeatHoldResponseDto(
        Long scheduleSeatId,
        Long venueSeatId,
        String seatGrade,
        BigDecimal price,
        LocalDateTime holdExpiresAt,
        long remainingSeconds
) {
}