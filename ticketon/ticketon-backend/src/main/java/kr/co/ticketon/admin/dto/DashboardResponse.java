package kr.co.ticketon.admin.dto;

import kr.co.ticketon.support.dto.AdminInquiryResponse;

import java.util.List;

// 관리자 대시보드 요약 데이터
public record DashboardResponse(
        // ===== 예매·결제 =====
        long todayBookingCount,          // 오늘 예매 확정 건수
        Double bookingChangeRate,        // 전일 대비 증감률(%). 어제가 0건이면 null
        long todayPaymentAmount,         // 오늘 매출(원) = 오늘 결제된 금액 - 그 결제의 환불액 (매출 통계의 순매출과 같은 기준)
        Double paymentChangeRate,        // 전일 대비 증감률(%). 어제 매출이 0원이면 null
        long cancelRequestCount,         // 오늘 취소된 예매 수
        long cancelPendingCount,         // 환불 대기 (취소됐는데 결제가 아직 PAID)

        // ===== 회원 =====
        long todaySignupCount,           // 오늘 가입
        long totalMemberCount,           // 누적 회원 (탈퇴 제외)

        // ===== 1:1 문의 =====
        long waitingInquiryCount,        // 답변 대기 수
        List<AdminInquiryResponse> recentInquiries,     // 최근 문의 5건 (상태 상관없이)

        // ===== 최근 예매 =====
        List<AdminRecentBookingResponse> recentBookings, // 최근 예매 5건 (상태 상관없이)

        // ===== 차트 (최근 7일) =====
        List<AdminDailyStat> dailyStats,                 // 6일 전 ~ 오늘, 7개 (데이터 없는 날도 0으로 포함, 금액은 순매출)
        List<AdminGenreStat> genreStats                  // 상위 5개 장르 + 기타
) {
}