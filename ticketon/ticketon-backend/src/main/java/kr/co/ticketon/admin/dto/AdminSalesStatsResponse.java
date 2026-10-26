package kr.co.ticketon.admin.dto;

import kr.co.ticketon.admin.constant.AdminStatsUnit;

import java.time.LocalDate;
import java.util.List;

/** 관리자 매출·통계 화면 전체 응답 */
public record AdminSalesStatsResponse(
        LocalDate from,
        LocalDate to,
        AdminStatsUnit unit,
        Summary summary,
        List<TrendItem> trend,
        List<PerformanceRank> topPerformances,
        List<ShareItem> genres,
        List<ShareItem> paymentMethods
) {
    /** 상단 요약 카드 */
    public record Summary(
            long grossAmount,          // 총 결제액
            long refundAmount,         // 환불액
            long netAmount,            // 순매출 = 총 결제액 - 환불액
            long refundPendingAmount,  // 환불 대기 (취소됐지만 아직 PAID)
            long paidBookingCount,     // 결제된 예매 수
            long soldSeatCount,        // 판매 좌석 수 (현재 확정 예매 기준)
            long cancelledBookingCount,// 기간 내 취소된 예매 수
            long avgOrderAmount        // 객단가 = 총 결제액 / 결제된 예매 수
    ) {
    }

    /** 매출 추이 한 칸 (label: 2026-10-26 또는 2026-10) */
    public record TrendItem(
            String label,
            long grossAmount,
            long refundAmount,
            long netAmount,
            long bookingCount
    ) {
    }

    /** 공연별 매출 순위 */
    public record PerformanceRank(
            int rank,
            String performanceId,
            String performanceName,
            String genre,
            long netAmount,
            long bookingCount,
            long soldSeatCount
    ) {
    }

    /** 비율 항목 (장르별 / 결제수단별) */
    public record ShareItem(
            String label,
            long netAmount,
            long bookingCount,
            double ratio  // 순매출 중 비율(%) 소수 첫째 자리
    ) {
    }
}