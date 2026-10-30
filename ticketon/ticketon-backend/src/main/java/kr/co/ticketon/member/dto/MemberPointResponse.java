package kr.co.ticketon.member.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 내 포인트 응답 (GET /api/members/me/points)
 * {
 *   "balance": 120200,
 *   "histories": [ { "id": 3, "type": "USE", "typeLabel": "사용", "amount": -180000, "balanceAfter": 120200,
 *                    "description": "예매 결제 포인트 사용", "bookingId": 9001, "createdAt": "2026-10-29T19:00:00" } ],
 *   "totalElements": 3, "page": 0, "totalPages": 1
 * }
 * amount 는 적립·복구가 +, 사용·회수가 - 값이다.
 */
public record MemberPointResponse(
        long balance,
        List<PointHistoryItem> histories,
        long totalElements,
        int page,
        int totalPages
) {

    public record PointHistoryItem(
            Long id,
            String type,
            String typeLabel,
            long amount,
            long balanceAfter,
            String description,
            Long bookingId,
            LocalDateTime createdAt
    ) {
    }
}
