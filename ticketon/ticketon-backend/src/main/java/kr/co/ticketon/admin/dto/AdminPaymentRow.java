package kr.co.ticketon.admin.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

// 결제 한 건의 결제 시각·순매출(결제금액 - 환불금액) (일별 합계 계산용, 서비스 내부에서만 사용)
public record AdminPaymentRow(
        LocalDateTime paidAt,
        BigDecimal amount
) {
}