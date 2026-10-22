package kr.co.ticketon.booking.entity;

public enum BookingStatus {
    PENDING,    // 결제 대기
    CONFIRMED,  // 예매 확정
    CANCELLED,  // 취소
    EXPIRED     // 결제 기한 만료
}
