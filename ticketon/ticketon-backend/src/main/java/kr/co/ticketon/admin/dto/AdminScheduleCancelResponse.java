package kr.co.ticketon.admin.dto;

import java.util.List;

/*
 * 예매가 있는 회차 취소 결과.
 *   pendingCancelled : 결제 대기라 바로 취소한 예매 수
 *   refunded         : 전액 환불까지 끝난 확정 예매 수
 *   failures         : 환불하지 못한 예매 (이유 포함) → 화면에서 [다시 시도] 또는 예매 관리에서 개별 처리
 */
public record AdminScheduleCancelResponse(
        Long scheduleId,
        int pendingCancelled,
        int refunded,
        List<Failure> failures
) {
    public record Failure(
            Long bookingId,
            String message
    ) {
    }
}