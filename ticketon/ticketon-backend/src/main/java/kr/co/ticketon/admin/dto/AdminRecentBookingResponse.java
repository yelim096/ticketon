package kr.co.ticketon.admin.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import kr.co.ticketon.booking.entity.Booking;
import kr.co.ticketon.booking.entity.BookingStatus;

// 대시보드 "최근 예매" 한 줄
public record AdminRecentBookingResponse(
        Long bookingId,
        String bookingNumber,
        Long memberId,
        String loginId,
        String nickname,
        BigDecimal finalAmount,
        BookingStatus status,
        LocalDateTime createdAt
) {
    // member는 @EntityGraph로 함께 조회했으므로 추가 쿼리가 나가지 않는다
    public static AdminRecentBookingResponse from(Booking booking) {
        return new AdminRecentBookingResponse(
                booking.getBookingId(),
                booking.getBookingNumber(),
                booking.getMember().getId(),
                booking.getMember().getLoginId(),
                booking.getMember().getNickname(),
                booking.getFinalAmount(),
                booking.getStatus(),
                booking.getCreatedAt()
        );
    }
}