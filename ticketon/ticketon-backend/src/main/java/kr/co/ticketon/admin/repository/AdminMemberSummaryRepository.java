package kr.co.ticketon.admin.repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import kr.co.ticketon.admin.dto.AdminStatusCount;
import kr.co.ticketon.booking.entity.Booking;
import kr.co.ticketon.payment.entity.PaymentStatus;
import kr.co.ticketon.support.entity.InquiryStatus;

/*
 * 회원 상세 요약용 조회 (예매·결제·문의를 회원 기준으로 셈).
 * 저장 메서드가 필요 없어서 JpaRepository 대신 Repository 를 쓴다 (조회 쿼리만)
 */
public interface AdminMemberSummaryRepository extends Repository<Booking, Long> {

    /* 예매 상태별 건수 */
    @Query("""
            select new kr.co.ticketon.admin.dto.AdminStatusCount(b.status, count(b))
            from Booking b
            where b.member.id = :memberId
            group by b.status
            """)
    List<AdminStatusCount> countBookingsByStatus(@Param("memberId") Long memberId);

    /* 마지막 예매 일시 (없으면 null) */
    @Query("""
            select max(b.createdAt)
            from Booking b
            where b.member.id = :memberId
            """)
    LocalDateTime findLastBookingAt(@Param("memberId") Long memberId);

    /*
     * 누적 결제액(순) = 결제금액 - 환불금액.
     * Payment 는 bookingId 값만 갖고 있어서 on 조건으로 예매와 연결한다 (매출 통계와 같은 방식)
     */
    @Query("""
            select coalesce(sum(p.amount - p.refundAmount), 0)
            from Payment p
            join Booking b on b.bookingId = p.bookingId
            where b.member.id = :memberId
              and p.status in :statuses
            """)
    BigDecimal sumNetPaid(@Param("memberId") Long memberId,
                          @Param("statuses") List<PaymentStatus> statuses);

    /* 문의 수 (status 가 null 이면 전체) */
    @Query("""
            select count(i)
            from Inquiry i
            where i.member.id = :memberId
              and (:status is null or i.status = :status)
            """)
    long countInquiries(@Param("memberId") Long memberId,
                        @Param("status") InquiryStatus status);
}