package kr.co.ticketon.booking.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import kr.co.ticketon.booking.entity.Booking;
import kr.co.ticketon.booking.entity.BookingStatus;

public record BookingResponse(
        Long bookingId,
        String bookingNumber,
        Long scheduleId,
        BookingStatus status,
        BigDecimal totalAmount,
        BigDecimal couponDiscount,
        BigDecimal pointUsed,
        BigDecimal finalAmount,
        LocalDateTime paymentDueAt,
        LocalDateTime createdAt
) {
    public static BookingResponse from(Booking booking) {
        return new BookingResponse(
                booking.getBookingId(),
                booking.getBookingNumber(),
                booking.getScheduleId(),
                booking.getStatus(),
                booking.getTotalAmount(),
                booking.getCouponDiscount(),
                booking.getPointUsed(),
                booking.getFinalAmount(),
                booking.getPaymentDueAt(),
                booking.getCreatedAt()
        );
    }
}