package kr.co.ticketon.admin.dto;

import java.time.LocalDateTime;

/*
 * 회원 상세 요약 카드.
 * - 예매: 전체 / 확정 / 취소 (결제 대기·기한 만료는 전체에만 포함)
 * - netPaidAmount: 누적 결제액(순) = 결제 완료·환불된 결제의 (결제금액 - 환불금액) 합계 → 매출 통계·대시보드와 같은 기준
 * - lastBookingAt: 마지막 예매 일시 (예매가 없으면 null)
 * - 문의: 전체 / 답변 대기
 */
public record AdminMemberSummaryResponse(
        Long memberId,
        long totalBookings,
        long confirmedBookings,
        long cancelledBookings,
        long netPaidAmount,
        LocalDateTime lastBookingAt,
        long inquiryCount,
        long waitingInquiryCount
) {
}