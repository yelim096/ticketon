package kr.co.ticketon.admin.repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Collection;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import kr.co.ticketon.payment.entity.Payment;
import kr.co.ticketon.payment.entity.PaymentStatus;
import kr.co.ticketon.admin.dto.AdminPaymentRow;
import kr.co.ticketon.admin.dto.AdminSalesRow;

/*
 * 관리자 전용 결제 조회 Repository.
 */
public interface AdminPaymentRepository extends JpaRepository<Payment, Long> {

    /*
     * 기간 안에 결제된 건의 순매출 합계 = 결제금액 - 환불금액 (결제가 없으면 0).
     * 매출 통계 화면(AdminSalesRow.net)과 같은 기준: 환불은 원래 결제일에서 뺀다
     */
    @Query("""
            select coalesce(sum(p.amount - p.refundAmount), 0)
            from Payment p
            where p.status in :statuses
              and p.paidAt >= :from
              and p.paidAt < :to
            """)
    BigDecimal sumPaidAmountBetween(
            @Param("statuses") List<PaymentStatus> statuses,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to
    );

    /* 기간 안에 결제된 건의 결제 시각·순매출(결제 - 환불) 목록 (일별 합계는 서비스에서 묶음) */
    @Query("""
            select new kr.co.ticketon.admin.dto.AdminPaymentRow(p.paidAt, p.amount - p.refundAmount)
            from Payment p
            where p.status in :statuses
              and p.paidAt >= :from
              and p.paidAt < :to
            """)
    List<AdminPaymentRow> findPaidBetween(
            @Param("statuses") List<PaymentStatus> statuses,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to
    );

    /* 여러 예매의 결제 목록 (id 오름차순 → 같은 예매에 결제가 여러 건이면 마지막 것이 최신) */
    List<Payment> findByBookingIdInOrderByIdAsc(Collection<Long> bookingIds);

    /*
     * 매출 통계: 기간 안에 결제된 건 + 예매 상태 + 공연 정보.
     * Payment·Booking은 서로 id 값만 갖고 있어서 on 조건으로 직접 연결한다 (AdminBookingRepository.countByGenre와 같은 방식)
     */
    @Query("""
            select new kr.co.ticketon.admin.dto.AdminSalesRow(
                    p.bookingId, p.paidAt, p.amount, p.refundAmount, p.status, p.paymentMethod,
                    b.status, perf.performanceId, perf.prfnm, perf.genrenm)
            from Payment p
            join Booking b on b.bookingId = p.bookingId
            join PerformanceSchedule s on s.scheduleId = b.scheduleId
            join s.performance perf
            where p.status in :statuses
              and p.paidAt >= :from
              and p.paidAt < :to
            """)
    List<AdminSalesRow> findSalesRowsBetween(
            @Param("statuses") List<PaymentStatus> statuses,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to
    );

    /* 예매의 가장 최근 결제 (관리자 취소: 결제 상태·금액 확인용) */
    Optional<Payment> findFirstByBookingIdOrderByIdDesc(Long bookingId);
}