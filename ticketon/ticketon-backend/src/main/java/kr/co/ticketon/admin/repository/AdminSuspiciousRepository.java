package kr.co.ticketon.admin.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import kr.co.ticketon.admin.dto.AdminBookingTimeRow;
import kr.co.ticketon.admin.dto.AdminSuspiciousCountRow;
import kr.co.ticketon.admin.dto.AdminSuspiciousSeatRow;
import kr.co.ticketon.booking.entity.Booking;
import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.member.entity.Role;

/*
 * 관리자 의심 예매 모니터링 — 조회만 (저장 없음 → JpaRepository 대신 Repository).
 * 예매(Booking)·예매 좌석(BookingSeat)은 박지민 님 엔티티라 고치지 않고 읽기만 한다.
 * 기간 조건은 모두 [from, to) — to 는 "조회 마지막 날 + 1일 0시"
 */
public interface AdminSuspiciousRepository extends Repository<Booking, Long> {

    /*
     * 회원별 예매 건수 묶음 (기간 안에 예매가 1건이라도 있는 일반 회원만).
     * sum(case when ... then 1 else 0 end) = 조건에 맞는 줄만 세기
     * 관리자 계정(role = ADMIN)은 테스트 예매가 많을 수 있어서 뺀다
     */
    @Query("""
            select new kr.co.ticketon.admin.dto.AdminSuspiciousCountRow(
                       m.id, m.loginId, m.nickname, m.status,
                       count(b),
                       sum(case when b.status = :confirmed then 1 else 0 end),
                       sum(case when b.status = :cancelled and b.cancelledBy = :byMember then 1 else 0 end),
                       sum(case when b.status = :expired then 1 else 0 end),
                       max(b.createdAt))
            from Booking b
            join b.member m
            where b.createdAt >= :from
              and b.createdAt < :to
              and m.role = :role
            group by m.id, m.loginId, m.nickname, m.status
            """)
    List<AdminSuspiciousCountRow> countByMember(@Param("from") LocalDateTime from,
                                                @Param("to") LocalDateTime to,
                                                @Param("role") Role role,
                                                @Param("confirmed") BookingStatus confirmed,
                                                @Param("cancelled") BookingStatus cancelled,
                                                @Param("expired") BookingStatus expired,
                                                @Param("byMember") String byMember);

    /*
     * 한 회원이 한 회차에서 가진 좌석 수 (결제 대기·확정 예매만, minSeats 이상만).
     * 1회 예매는 최대 4석이지만 예매를 여러 번 나눠 하면 한 회차 좌석을 많이 모을 수 있어서 따로 본다
     */
    @Query("""
            select new kr.co.ticketon.admin.dto.AdminSuspiciousSeatRow(m.id, b.scheduleId, count(bs))
            from BookingSeat bs
            join bs.booking b
            join b.member m
            where b.status in :statuses
              and b.createdAt >= :from
              and b.createdAt < :to
              and m.role = :role
            group by m.id, b.scheduleId
            having count(bs) >= :minSeats
            """)
    List<AdminSuspiciousSeatRow> findSeatOverLimit(@Param("from") LocalDateTime from,
                                                   @Param("to") LocalDateTime to,
                                                   @Param("role") Role role,
                                                   @Param("statuses") Collection<BookingStatus> statuses,
                                                   @Param("minSeats") long minSeats);

    /*
     * 예매 시각 목록 (회원별 → 시간순). 짧은 시간 연속 예매는 Java 에서 계산한다.
     * 전체 회원이 아니라 "예매 시도가 기준 이상인 회원"만 넘겨받아서 양을 줄인다
     */
    @Query("""
            select new kr.co.ticketon.admin.dto.AdminBookingTimeRow(b.member.id, b.createdAt)
            from Booking b
            where b.member.id in :memberIds
              and b.createdAt >= :from
              and b.createdAt < :to
            order by b.member.id, b.createdAt
            """)
    List<AdminBookingTimeRow> findBookingTimes(@Param("memberIds") Collection<Long> memberIds,
                                               @Param("from") LocalDateTime from,
                                               @Param("to") LocalDateTime to);
}