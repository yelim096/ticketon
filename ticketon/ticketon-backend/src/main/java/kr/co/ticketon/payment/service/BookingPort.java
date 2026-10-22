package kr.co.ticketon.payment.service;

import java.math.BigDecimal;
import java.util.List;

/**
 * payment/ticket 이 booking 도메인에 필요로 하는 기능.
 * 구현체는 3번(박지민, booking)이 작성한다. (인터페이스만 합의하면 병렬 개발 가능)
 */
public interface BookingPort {
    /** 예매 소유자 검증 + 최종 결제금액(final_amount) 반환. PENDING 상태가 아니면 예외 */
    BigDecimal getPayableAmount(Long bookingId, Long memberId);

    /** 예매 소유자 확인 (결제·티켓 조회 시 다른 회원의 예매 접근 차단) */
    boolean isOwner(Long bookingId, Long memberId);

    /** 결제 완료 처리: booking.status = CONFIRMED, schedule_seat.status = BOOKED */
    void markPaid(Long bookingId);

    /** 환불/취소 시 예매 상태 복구는 booking 쪽에서 처리 */
    List<Long> getBookingSeatIds(Long bookingId);

    /** 회원의 결제 완료 예매 좌석 id 목록 (내 티켓 조회용) */
    List<Long> getPaidBookingSeatIdsByMember(Long memberId);
}
