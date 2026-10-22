package kr.co.ticketon.admin.dto;

import kr.co.ticketon.support.dto.AdminInquiryResponse;

import java.util.List;

// 관리자 대시보드 요약 데이터
public record DashboardResponse(
        // ===== 예매·결제 (팀원 코드 연결 전까지 0 / null) =====
        long todayBookingCount,          // 오늘 예매 건수
        Double bookingChangeRate,        // 전일 대비 예매 증감률(%). 계산 전이면 null
        long todayPaymentAmount,         // 오늘 결제 금액(원)
        Double paymentChangeRate,        // 전일 대비 결제 증감률(%). 계산 전이면 null
        long cancelRequestCount,         // 취소·환불 요청 건수
        long cancelPendingCount,         // 그중 처리 대기 건수

        // ===== 회원 =====
        long todaySignupCount,           // 오늘 가입
        long totalMemberCount,           // 누적 회원 (탈퇴 제외)

        // ===== 1:1 문의 =====
        long waitingInquiryCount,        // 답변 대기 수
        List<AdminInquiryResponse> recentInquiries   // 최근 문의 5건 (상태 상관없이)
) {
}