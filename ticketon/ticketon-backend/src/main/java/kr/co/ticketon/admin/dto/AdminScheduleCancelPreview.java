package kr.co.ticketon.admin.dto;

import java.math.BigDecimal;

/*
 * 회차 취소 전 확인 화면: 이 회차를 취소하면 무엇이 처리되는지.
 *   confirmedCount       : 전액 환불될 확정 예매 수
 *   refundAmount         : 환불 예정 금액 (결제 완료 금액 합계)
 *   pendingCount         : 결제 전이라 바로 취소되는 예매 수
 *   usedTicketBookings   : 이미 입장한 티켓이 있어 환불할 수 없는 예매 수 (취소해도 남음)
 * confirmedCount·pendingCount 가 모두 0 이면 화면은 기존 "간단 취소"(PATCH .../cancel)로 처리한다
 */
public record AdminScheduleCancelPreview(
        Long scheduleId,
        String status,
        long confirmedCount,
        BigDecimal refundAmount,
        long pendingCount,
        long usedTicketBookings
) {
}