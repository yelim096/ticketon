package kr.co.ticketon.payment.service;

import kr.co.ticketon.payment.dto.PaymentSummaryResponse;
import java.math.BigDecimal;
import java.util.List;

/**
 * payment/ticket 이 booking 도메인에 필요로 하는 기능.
 * 구현체는 3번(박지민, booking)이 작성한다. (인터페이스만 합의하면 병렬 개발 가능)
 */
public interface BookingPort {
    /** 예매 소유자 검증 + 최종 결제금액(final_amount) 반환. PENDING 상태가 아니면 예외 */
    BigDecimal getPayableAmount(Long bookingId, Long memberId);


    /** Validates requested points against the member balance and stores the payable amount on the pending booking. */
    BigDecimal preparePaymentAmount(
            Long bookingId,
            Long memberId,
            Long memberCouponId,
            Long requestedPoints
    );

    /** 결제 화면용 예매 요약. 본인 예매가 아니거나 PENDING 이 아니면 예외 */
    PaymentSummaryResponse getPaymentSummary(Long bookingId, Long memberId);

    /** 예매 소유자 확인 (결제·티켓 조회 시 다른 회원의 예매 접근 차단) */
    boolean isOwner(Long bookingId, Long memberId);

    /** 결제 완료 처리: booking.status = CONFIRMED, schedule_seat.status = BOOKED */
    /** Deducts applied points and confirms the booking. Returns false if the pending booking or point balance changed. */
    boolean markPaid(Long bookingId);

    /** 결제 마감 시각(payment_due_at)이 지났으면 true. 마감 정보가 없으면 false. */
    default boolean isPaymentExpired(Long bookingId) {
        return false;
    }

    /** Restores points used by a successfully refunded booking. */
    void restoreUsedPoints(Long bookingId);

    void releaseReservedCoupon(Long bookingId);

    /** 환불/취소 시 예매 상태 복구는 booking 쪽에서 처리 */
    List<Long> getBookingSeatIds(Long bookingId);

    /** 회원의 결제 완료 예매 좌석 id 목록 (내 티켓 조회용) */
    List<Long> getPaidBookingSeatIdsByMember(Long memberId);
}
