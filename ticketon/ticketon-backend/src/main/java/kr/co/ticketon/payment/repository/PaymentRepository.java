package kr.co.ticketon.payment.repository;

import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.payment.entity.Payment;

import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import kr.co.ticketon.payment.entity.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    Optional<Payment> findByPaymentKey(String paymentKey);
    Optional<Payment> findFirstByBookingIdOrderByIdDesc(Long bookingId);

    Optional<Payment> findFirstByBookingIdAndStatusOrderByIdDesc(Long bookingId, PaymentStatus status);

    /** Serialize confirmation attempts for the same payment row until the transaction commits. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Payment p WHERE p.id = :paymentId")
    Optional<Payment> findByIdWithLock(@Param("paymentId") Long paymentId);

    /**
     * 실제 결제 완료된 예매 건수를 기준으로 공연 랭킹을 조회한다.
     *
     * 집계 조건:
     * 1. Payment 상태가 PAID
     * 2. Booking 상태가 CONFIRMED
     * 3. 공연 상태가 공연예정 또는 공연중
     * 4. 선택한 장르가 있으면 해당 장르만 조회
     *
     * 같은 예매가 중복 집계되지 않도록 bookingId를 DISTINCT 처리한다.
     */
    @Query("""
            SELECT
                s.performance.performanceId,
                COUNT(DISTINCT b.bookingId)
            FROM Payment p
            JOIN Booking b
                ON b.bookingId = p.bookingId
            JOIN PerformanceSchedule s
                ON s.scheduleId = b.scheduleId
            WHERE p.status = :paymentStatus
              AND b.status = :bookingStatus
              AND s.performance.prfState IN :prfStates
              AND (
                    :genre IS NULL
                    OR :genre = ''
                    OR s.performance.genrenm = :genre
              )
            GROUP BY s.performance.performanceId
            ORDER BY COUNT(DISTINCT b.bookingId) DESC,
                     s.performance.performanceId ASC
            """)
    List<Object[]> findPerformanceRankingByPaidCount(
            @Param("paymentStatus") PaymentStatus paymentStatus,
            @Param("bookingStatus") BookingStatus bookingStatus,
            @Param("prfStates") List<String> prfStates,
            @Param("genre") String genre,
            Pageable pageable
    );
}
