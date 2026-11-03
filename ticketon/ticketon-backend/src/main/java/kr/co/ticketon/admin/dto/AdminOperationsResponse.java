package kr.co.ticketon.admin.dto;

import java.util.List;

/*
 * 대시보드 "오늘 운영" 영역.
 * 환불 대기·답변 대기 문의 수는 기존 대시보드 응답(DashboardResponse)에 이미 있어서 여기서는 뺐다
 *
 *   pendingPaymentCount     : 결제 대기(PENDING) 예매 수 (결제 화면에 머무는 중이거나 기한 만료 처리 전)
 *   refundRemainingCount    : 환불이 덜 끝난 취소 회차 수
 *   noSeatScheduleCount     : 앞으로 14일 안에 시작하는데 좌석이 없는 회차 수
 *   schedules               : 오늘·내일 시작하는 회차 (취소 제외, 시작 시간순)
 *   attentionSchedules      : 확인이 필요한 회차 (위 두 종류, 각각 최대 5건)
 */
public record AdminOperationsResponse(
        long pendingPaymentCount,
        long refundRemainingCount,
        long noSeatScheduleCount,
        List<AdminOperationScheduleRow> schedules,
        List<AdminAttentionSchedule> attentionSchedules
) {
}