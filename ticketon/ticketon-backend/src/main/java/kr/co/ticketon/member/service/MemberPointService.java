package kr.co.ticketon.member.service;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.member.dto.MemberPointResponse;
import kr.co.ticketon.member.dto.MemberPointResponse.PointHistoryItem;
import lombok.RequiredArgsConstructor;

/**
 * 회원 포인트 잔액(member.point_balance)과 이력(point_history)을 함께 바꾸는 곳.
 *
 * 동시성 규칙
 *  - 잔액은 "읽고 → 계산해서 → 엔티티로 저장"하지 않는다. 그 사이 다른 요청(결제·환불·관리자 지급)이
 *    바꾼 값을 덮어쓰기 때문이다(lost update).
 *  - 대신 UPDATE member SET point_balance = point_balance ± ? 한 문장으로 바꾼다.
 *    차감은 WHERE point_balance >= ? 조건으로 "잔액보다 많이 쓰기"를 DB 가 막는다.
 *  - UPDATE 가 회원 행을 잠그므로, 같은 트랜잭션 안에서 다시 읽은 잔액이 곧 이력의 balance_after 다.
 *
 * 결제·환불(payment 패키지)에서 쓰는 방법 — 예매 결제 트랜잭션 안에서 호출하면 함께 커밋·롤백된다.
 *   결제 확정 : memberPointService.recordUse(memberId, bookingId, pointUsed, "예매 결제 포인트 사용")
 *               → 잔액은 JdbcBookingAdapter.markPaid 가 차감하므로 이력만 남긴다 (use 를 쓰면 두 번 차감)
 *   취소·환불 : memberPointService.restore(memberId, bookingId, pointUsed, "예매 취소 포인트 복구")
 *               → 같은 예매를 두 번 복구하지 않는다 (재시도·중복 호출 안전)
 *
 * point_history.type 값: SIGNUP(가입 축하), USE(사용), REFUND(취소 복구), ADMIN_GRANT·ADMIN_REVOKE(관리자, admin 패키지)
 */
@Service
@RequiredArgsConstructor
public class MemberPointService {

    public static final String TYPE_SIGNUP = "SIGNUP";
    public static final String TYPE_USE = "USE";
    public static final String TYPE_REFUND = "REFUND";
    public static final String TYPE_BOOKING_EARN = "BOOKING_EARN";

    private static final int MAX_PAGE_SIZE = 50;

    private static final Map<String, String> TYPE_LABELS = Map.of(
            TYPE_SIGNUP, "가입 축하",
            TYPE_USE, "사용",
            TYPE_REFUND, "취소 복구",
            TYPE_BOOKING_EARN, "관람 후 적립",
            "ADMIN_GRANT", "지급",
            "ADMIN_REVOKE", "회수");

    private final JdbcTemplate jdbcTemplate;

    /**
     * 가입 축하 포인트 이력. 잔액은 가입할 때 Member.earnPoint 로 이미 넣었으므로 이력만 남긴다.
     * (회원 저장과 같은 트랜잭션에서 호출)
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordSignupBonus(Long memberId, long amount, long balanceAfter) {
        if (amount <= 0) {
            return;
        }
        insertHistory(memberId, null, TYPE_SIGNUP, amount, balanceAfter, "회원가입 축하 포인트");
    }

    /**
     * 포인트 사용 (예매 결제 확정 시). 잔액이 모자라면 POINT_NOT_ENOUGH — 호출한 트랜잭션 전체가 롤백된다.
     *
     * @return 사용 후 잔액
     */
    @Transactional
    public long use(Long memberId, Long bookingId, long amount, String description) {
        if (amount <= 0) {
            return balanceOf(memberId);
        }
        int updated = jdbcTemplate.update("""
                UPDATE member
                SET point_balance = point_balance - ?, updated_at = NOW(3)
                WHERE member_id = ? AND status = 'ACTIVE' AND point_balance >= ?
                """, amount, memberId, amount);
        if (updated != 1) {
            throw new BusinessException(ErrorCode.POINT_NOT_ENOUGH);
        }
        long after = balanceOf(memberId);
        insertHistory(memberId, bookingId, TYPE_USE, -amount, after, description);
        return after;
    }

    /**
     * 잔액은 호출한 쪽이 이미 차감했을 때 사용 이력만 남긴다. (결제 확정 JdbcBookingAdapter.markPaid)
     * 같은 트랜잭션 안에서 차감 직후 호출하므로, 지금 잔액이 곧 사용 후 잔액이다.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordUse(Long memberId, Long bookingId, long amount, String description) {
        if (amount <= 0) {
            return;
        }
        insertHistory(memberId, bookingId, TYPE_USE, -amount, balanceOf(memberId), description);
    }

    /** 관람 완료 예매 포인트 적립. 호출 쪽에서 예매 행을 잠그고 같은 예매의 중복 적립을 막는다. */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean earnForBooking(Long memberId, Long bookingId, long amount, String description) {
        if (amount <= 0) {
            return false;
        }

        // 회원 행 잠금으로 다른 포인트 변경과 직렬화하고, balance_after 를 정확히 기록한다.
        List<Long> locked = jdbcTemplate.queryForList(
                "SELECT member_id FROM member WHERE member_id = ? FOR UPDATE", Long.class, memberId);
        if (locked.isEmpty()) {
            return false;
        }

        int updated = jdbcTemplate.update("""
                UPDATE member
                SET point_balance = point_balance + ?, updated_at = NOW(3)
                WHERE member_id = ?
                """, amount, memberId);
        if (updated != 1) {
            return false;
        }

        insertHistory(memberId, bookingId, TYPE_BOOKING_EARN, amount, balanceOf(memberId), description);
        return true;
    }

    /**
     * 예매 취소·환불 시 사용한 포인트 복구. 같은 예매로 이미 복구했으면 아무것도 하지 않는다.
     * 탈퇴 회원에게도 복구한다 (관리자 취소로 환불되는 경우 이력이 남아야 하므로).
     *
     * @return 이번 호출에서 실제로 복구했으면 true
     */
    @Transactional
    public boolean restore(Long memberId, Long bookingId, long amount, String description) {
        if (amount <= 0 || bookingId == null) {
            return false;
        }
        // 회원 행을 먼저 잠근다 → 같은 예매에 대한 동시 복구 요청은 여기서 줄을 선다
        List<Long> locked = jdbcTemplate.queryForList(
                "SELECT member_id FROM member WHERE member_id = ? FOR UPDATE", Long.class, memberId);
        if (locked.isEmpty()) {
            throw new BusinessException(ErrorCode.MEMBER_NOT_FOUND);
        }
        Integer alreadyRestored = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM point_history WHERE booking_id = ? AND member_id = ? AND type = ?",
                Integer.class, bookingId, memberId, TYPE_REFUND);
        if (alreadyRestored != null && alreadyRestored > 0) {
            return false;
        }
        jdbcTemplate.update("""
                UPDATE member
                SET point_balance = point_balance + ?, updated_at = NOW(3)
                WHERE member_id = ?
                """, amount, memberId);
        insertHistory(memberId, bookingId, TYPE_REFUND, amount, balanceOf(memberId), description);
        return true;
    }

    /** 내 포인트: 잔액 + 이력 (최근순, 페이지, 기간 전체) */
    @Transactional(readOnly = true)
    public MemberPointResponse getMyPoints(Long memberId, int page, int size) {
        return getMyPoints(memberId, page, size, null, null);
    }

    /**
     * 내 포인트: 잔액 + 이력 (최근순, 페이지)
     *
     * @param from 이 날짜부터 (null 이면 처음부터)
     * @param to   이 날짜까지, 그날 하루 포함 (null 이면 오늘까지)
     */
    @Transactional(readOnly = true)
    public MemberPointResponse getMyPoints(Long memberId, int page, int size, LocalDate from, LocalDate to) {
        int safeSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        int safePage = Math.max(0, page);

        // 기간 조건은 값이 있을 때만 붙이고, 값은 ? 로만 넘긴다
        StringBuilder where = new StringBuilder("WHERE member_id = ?");
        List<Object> args = new ArrayList<>(List.of(memberId));
        if (from != null) {
            where.append(" AND created_at >= ?");
            args.add(from.atStartOfDay());
        }
        if (to != null) {
            where.append(" AND created_at < ?");
            args.add(to.plusDays(1).atStartOfDay());
        }

        long balance = balanceOf(memberId);
        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM point_history " + where, Long.class, args.toArray());
        long totalElements = total == null ? 0 : total;

        List<PointHistoryItem> items = jdbcTemplate.query("""
                SELECT point_history_id, type, amount, balance_after, description, booking_id, created_at
                FROM point_history
                """ + where + """

                ORDER BY created_at DESC, point_history_id DESC
                LIMIT ? OFFSET ?
                """, (rs, rowNum) -> {
            String type = rs.getString("type");
            Timestamp createdAt = rs.getTimestamp("created_at");
            long bookingId = rs.getLong("booking_id");
            Long bookingIdOrNull = rs.wasNull() ? null : bookingId; // getLong 바로 뒤에 확인해야 NULL 여부가 맞다
            return new PointHistoryItem(
                    rs.getLong("point_history_id"),
                    type,
                    TYPE_LABELS.getOrDefault(type, type),
                    rs.getLong("amount"),
                    rs.getLong("balance_after"),
                    rs.getString("description"),
                    bookingIdOrNull,
                    createdAt == null ? null : createdAt.toLocalDateTime());
        }, pageArgs(args, safeSize, (long) safePage * safeSize));

        int totalPages = (int) ((totalElements + safeSize - 1) / safeSize);
        return new MemberPointResponse(balance, items, totalElements, safePage, totalPages);
    }

    private static Object[] pageArgs(List<Object> args, int limit, long offset) {
        List<Object> all = new ArrayList<>(args);
        all.add(limit);
        all.add(offset);
        return all.toArray();
    }

    private long balanceOf(Long memberId) {
        List<Long> rows = jdbcTemplate.queryForList(
                "SELECT point_balance FROM member WHERE member_id = ?", Long.class, memberId);
        if (rows.isEmpty()) {
            throw new BusinessException(ErrorCode.MEMBER_NOT_FOUND);
        }
        Long balance = rows.get(0);
        return balance == null ? 0L : balance;
    }

    private void insertHistory(Long memberId, Long bookingId, String type, long amount, long balanceAfter,
                               String description) {
        jdbcTemplate.update("""
                INSERT INTO point_history (member_id, booking_id, type, amount, balance_after, description, created_at)
                VALUES (?, ?, ?, ?, ?, ?, NOW(3))
                """, memberId, bookingId, type, amount, balanceAfter, description);
    }
}
