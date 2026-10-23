package kr.co.ticketon.admin.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import kr.co.ticketon.booking.entity.Booking;
import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.payment.entity.Payment;
import kr.co.ticketon.payment.entity.PaymentStatus;
import kr.co.ticketon.schedule.entity.PerformanceSchedule;

// 관리자 예매 목록 한 줄
public record AdminBookingListResponse(
        Long bookingId,
        String bookingNumber,
        Long memberId,
        String loginId,
        String nickname,
        String performanceTitle,     // 공연명 (회차 정보가 없으면 null)
        LocalDateTime startAt,       // 회차 시작 일시
        long seatCount,
        BigDecimal totalAmount,
        BigDecimal discountAmount,   // 쿠폰 + 포인트
        BigDecimal finalAmount,
        BookingStatus status,
        PaymentStatus paymentStatus, // 가장 최근 결제의 상태 (결제가 없으면 null)
        LocalDateTime createdAt
) {
    /*
     * member 는 쿼리에서 함께 가져왔고(join fetch), schedule·payment 는 서비스에서 한 번에 모아 온 것을 넘겨받는다
     * 목록 10줄이어도 쿼리 수가 늘지 않는다 (N+1 방지)
     */
    public static AdminBookingListResponse of(Booking b, PerformanceSchedule schedule, long seatCount, Payment payment) {
        return new AdminBookingListResponse(
                b.getBookingId(),
                b.getBookingNumber(),
                b.getMember().getId(),
                b.getMember().getLoginId(),
                b.getMember().getNickname(),
                schedule != null ? schedule.getPerformance().getPrfnm() : null,
                schedule != null ? schedule.getStartAt() : null,
                seatCount,
                b.getTotalAmount(),
                discountOf(b),
                b.getFinalAmount(),
                b.getStatus(),
                payment != null ? payment.getStatus() : null,
                b.getCreatedAt()
        );
    }

    // 할인 금액 = 쿠폰 할인 + 사용 포인트 (null 이면 0)
    public static BigDecimal discountOf(Booking b) {
        BigDecimal coupon = b.getCouponDiscount() != null ? b.getCouponDiscount() : BigDecimal.ZERO;
        BigDecimal point = b.getPointUsed() != null ? b.getPointUsed() : BigDecimal.ZERO;
        return coupon.add(point);
    }
}