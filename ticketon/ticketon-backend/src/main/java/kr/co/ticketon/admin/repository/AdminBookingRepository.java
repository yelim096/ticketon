package kr.co.ticketon.admin.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import kr.co.ticketon.payment.entity.PaymentStatus;
import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import kr.co.ticketon.booking.entity.Booking;
import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.admin.dto.AdminGenreStat;

/*
 * 관리자 전용 예매 조회 Repository.
 */
public interface AdminBookingRepository extends JpaRepository<Booking, Long> {

    /* 기간 안에 만들어진 특정 상태의 예매 수 (오늘 예매 = CONFIRMED) */
    @Query("""
            select count(b)
            from Booking b
            where b.status = :status
              and b.createdAt >= :from
              and b.createdAt < :to
            """)
    long countCreatedBetween(
            @Param("status") BookingStatus status,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to
    );

    /* 기간 안에 취소된 예매 수 */
    @Query("""
            select count(b)
            from Booking b
            where b.status = :cancelled
              and b.cancelledAt >= :from
              and b.cancelledAt < :to
            """)
    long countCancelledBetween(
            @Param("cancelled") BookingStatus cancelled,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to
    );

    /*
     * 환불 대기: 예매는 취소됐는데 결제는 아직 PAID(환불 전)인 건수.
     * Payment는 booking과 연관관계 없이 bookingId 값만 갖고 있어서 exists 서브쿼리로 확인한다.
     */
    @Query("""
            select count(b)
            from Booking b
            where b.status = :cancelled
              and exists (
                  select p.id
                  from Payment p
                  where p.bookingId = b.bookingId
                    and p.status = :paid
              )
            """)
    long countRefundPending(
            @Param("cancelled") BookingStatus cancelled,
            @Param("paid") PaymentStatus paid
    );

    /* 최근 예매 (회원 정보 함께 조회 → N+1 방지) */
    @EntityGraph(attributePaths = "member")
    Page<Booking> findAllByOrderByBookingIdDesc(Pageable pageable);

    /* 기간 안에 만들어진 특정 상태 예매의 생성 시각 목록 (일별 건수는 서비스에서 묶음) */
    @Query("""
            select b.createdAt
            from Booking b
            where b.status = :status
              and b.createdAt >= :from
              and b.createdAt < :to
            """)
    List<LocalDateTime> findCreatedAtBetween(
            @Param("status") BookingStatus status,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to
    );

    /*
     * 장르별 예매 건수 (기간 안, 특정 상태).
     * Booking은 회차를 scheduleId 값으로만 갖고 있어서 on 조건으로 회차와 직접 연결한다.
     */
    @Query("""
            select new kr.co.ticketon.admin.dto.AdminGenreStat(p.genrenm, count(b))
            from Booking b
            join PerformanceSchedule s on s.scheduleId = b.scheduleId
            join s.performance p
            where b.status = :status
              and b.createdAt >= :from
              and b.createdAt < :to
            group by p.genrenm
            order by count(b) desc
            """)
    List<AdminGenreStat> countByGenre(
            @Param("status") BookingStatus status,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to
    );

    /*
     * 관리자 예매 검색 (조건이 null·빈 문자열이면 무시).
     * - 기간: 예매일(createdAt) 기준, to 는 "다음 날 0시 미만"으로 넘어온다
     * - 검색어: 예매번호·아이디·이메일 중 하나라도 포함
     * - 결제 상태: 그 상태의 결제가 하나라도 있는 예매
     * - 회원: 회원 번호로 정확히 일치 (회원 상세 → 예매 내역 바로가기). 아이디 검색(like)은 user1 이 user10 까지 찾아서 따로 둔다
     * member 는 목록에 바로 쓰므로 join fetch (N+1 방지)
     */
    @Query(
            value = """
                    select b
                    from Booking b
                    join fetch b.member m
                    where (:status is null or b.status = :status)
                      and (:memberId is null or m.id = :memberId)
                      and (:from is null or b.createdAt >= :from)
                      and (:to is null or b.createdAt < :to)
                      and (:keyword = ''
                           or b.bookingNumber like concat('%', :keyword, '%')
                           or m.loginId like concat('%', :keyword, '%')
                           or m.email like concat('%', :keyword, '%'))
                      and (:paymentStatus is null or exists (
                           select p.id from Payment p
                           where p.bookingId = b.bookingId and p.status = :paymentStatus))
                    """,
            countQuery = """
                    select count(b)
                    from Booking b
                    join b.member m
                    where (:status is null or b.status = :status)
                      and (:memberId is null or m.id = :memberId)
                      and (:from is null or b.createdAt >= :from)
                      and (:to is null or b.createdAt < :to)
                      and (:keyword = ''
                           or b.bookingNumber like concat('%', :keyword, '%')
                           or m.loginId like concat('%', :keyword, '%')
                           or m.email like concat('%', :keyword, '%'))
                      and (:paymentStatus is null or exists (
                           select p.id from Payment p
                           where p.bookingId = b.bookingId and p.status = :paymentStatus))
                    """
    )
    Page<Booking> search(
            @Param("status") BookingStatus status,
            @Param("paymentStatus") PaymentStatus paymentStatus,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to,
            @Param("keyword") String keyword,
            @Param("memberId") Long memberId,
            Pageable pageable
    );

    /* 예매 하나 + 회원 */
    @Query("""
            select b
            from Booking b
            join fetch b.member
            where b.bookingId = :bookingId
            """)
    Optional<Booking> findDetailById(@Param("bookingId") Long bookingId);

    /*
     * 예매 하나를 쓰기 잠금(SELECT ... FOR UPDATE)으로 조회 (관리자 취소).
     * 회원 취소도 같은 예매 행을 먼저 잠그기 때문에, 동시에 눌러도 한쪽은 기다렸다가 "이미 취소됨"으로 막힌다
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select b
            from Booking b
            where b.bookingId = :bookingId
            """)
    Optional<Booking> findByIdForUpdate(@Param("bookingId") Long bookingId);
}