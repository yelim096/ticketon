
package kr.co.ticketon.seat.entity;

public enum ScheduleSeatStatus {

    AVAILABLE, // 예매 가능
    HELD,      // 임시 선점 중
    BOOKED,    // 예매 완료
    BLOCKED    // 관리자 판매 중지
}
