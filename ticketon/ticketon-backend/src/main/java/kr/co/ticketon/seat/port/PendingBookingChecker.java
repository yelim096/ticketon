package kr.co.ticketon.seat.port;

import java.util.Collection;
import java.util.Optional;

public interface PendingBookingChecker {
    /** 해당 좌석이 결제 대기(PENDING) 예매에 포함돼 있으면 true */
    boolean hasPendingBooking(Collection<Long> scheduleSeatIds);
    Optional<Long> findActivePendingBookingId(Long memberId, Long scheduleId);
}
