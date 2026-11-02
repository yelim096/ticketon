package kr.co.ticketon.booking.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;

import kr.co.ticketon.booking.entity.Booking;
import kr.co.ticketon.booking.entity.BookingStatus;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    // 예매 번호로 조회
    Optional<Booking> findByBookingNumber(String bookingNumber);

    // 회원별 예매 목록 조회 (최신순)
    List<Booking> findAllByMember_IdOrderByCreatedAtDesc(Long memberId);

    // 회원의 특정 상태 예매 목록 조회
    List<Booking> findAllByMember_IdAndStatusOrderByCreatedAtDesc(
            Long memberId,
            BookingStatus status
    );

    // 공연 회차별 예매 목록 조회
    List<Booking> findAllByScheduleIdOrderByCreatedAtDesc(Long scheduleId);

    // 결제 기한이 지난 결제 대기 예매 조회
    List<Booking> findAllByStatusAndPaymentDueAtBefore(
            BookingStatus status,
            LocalDateTime now
    );

    // 특정 회원의 예매 단건 조회
    Optional<Booking> findByBookingIdAndMember_Id(
            Long bookingId,
            Long memberId
    );

    // 특정 회차의 상태별 예매 수
    long countByScheduleIdAndStatus(
            Long scheduleId,
            BookingStatus status
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
    SELECT b
    FROM Booking b
    WHERE b.status = :status
      AND b.paymentDueAt IS NOT NULL
      AND b.paymentDueAt <= :now
    ORDER BY b.paymentDueAt ASC
    """)
    List<Booking> findExpiredBookingsWithLock(
            @Param("status") BookingStatus status,
            @Param("now") LocalDateTime now
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
    SELECT b
    FROM Booking b
    WHERE b.bookingId = :bookingId
      AND b.member.id = :memberId
    """)
    Optional<Booking> findByBookingIdAndMemberIdWithLock(
            @Param("bookingId") Long bookingId,
            @Param("memberId") Long memberId
    );

    @Query("""
        select b.bookingId
        from Booking b
        where b.member.id = :memberId
          and b.scheduleId = :scheduleId
          and b.status = :status
          and b.paymentDueAt > :now
        order by b.createdAt desc
        """)
    List<Long> findActivePendingIds(@Param("memberId") Long memberId,
                                    @Param("scheduleId") Long scheduleId,
                                    @Param("status") BookingStatus status,
                                    @Param("now") LocalDateTime now);
}