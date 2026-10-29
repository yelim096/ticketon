package kr.co.ticketon.admin.dto;

import java.time.LocalDateTime;

import kr.co.ticketon.admin.entity.PointHistory;

// 포인트 이력 한 줄 (amount 는 부호 포함: 지급 +, 회수·사용 -)
public record AdminPointHistoryResponse(
        Long pointHistoryId,
        String type,
        Long amount,
        Long balanceAfter,
        String description,
        Long bookingId,
        LocalDateTime createdAt
) {
    public static AdminPointHistoryResponse from(PointHistory h) {
        return new AdminPointHistoryResponse(h.getPointHistoryId(), h.getType(), h.getAmount(),
                h.getBalanceAfter(), h.getDescription(), h.getBookingId(), h.getCreatedAt());
    }
}