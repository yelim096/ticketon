package kr.co.ticketon.member.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 마이페이지 예매 요약 한 줄.
 * 필드 이름은 예매 API(BookingResponse)와 같게 맞춰서, 프런트가 같은 코드로 그릴 수 있게 했다.
 * 공연 정보(performanceId·performanceTitle·startAt·venueName·poster)와 좌석 수(seatCount)가 더 붙는다.
 */
public record MyBookingSummary(
        Long bookingId,
        String bookingNumber,
        String status,
        BigDecimal totalAmount,
        BigDecimal couponDiscount,
        BigDecimal pointUsed,
        BigDecimal finalAmount,
        BigDecimal cancelFee,
        LocalDateTime paymentDueAt,
        LocalDateTime createdAt,
        String performanceId,
        String performanceTitle,
        LocalDateTime startAt,
        String venueName,
        String poster,
        int seatCount
) {
}
