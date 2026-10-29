package kr.co.ticketon.admin.dto;

import java.time.LocalDate;

// 대시보드 추이 차트 하루치 (예매 확정 건수 + 결제 금액)
public record AdminDailyStat(
        LocalDate date,
        long bookingCount,
        long paymentAmount  // 순매출(원)
) {
}