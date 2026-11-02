package kr.co.ticketon.admin.dto;

import java.time.LocalDateTime;

/* 의심 예매 조회용 — 예매 시각 (짧은 시간 연속 예매 계산) */
public record AdminBookingTimeRow(
        Long memberId,
        LocalDateTime createdAt
) {
}