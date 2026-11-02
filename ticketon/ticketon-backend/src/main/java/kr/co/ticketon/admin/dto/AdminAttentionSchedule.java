package kr.co.ticketon.admin.dto;

import java.time.LocalDateTime;

/*
 * 대시보드 "확인이 필요한 회차" 한 줄.
 *   type  : REFUND_REMAINING = 취소한 회차인데 확정 예매가 남아 있음 (일괄 환불 중 실패 등) → count = 남은 예매 수
 *           NO_SEATS         = 곧 시작하는 회차인데 좌석이 없음 (회원이 예매할 수 없음) → count = 0
 */
public record AdminAttentionSchedule(
        Long scheduleId,
        String performanceId,
        String performanceTitle,
        LocalDateTime startAt,
        String type,
        Long count
) {
}