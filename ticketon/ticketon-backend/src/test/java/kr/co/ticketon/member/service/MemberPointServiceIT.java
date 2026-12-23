package kr.co.ticketon.member.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;

import kr.co.ticketon.admin.entity.PointHistory;
import kr.co.ticketon.admin.repository.AdminPointHistoryRepository;
import kr.co.ticketon.member.dto.MemberPointResponse.PointHistoryItem;
import kr.co.ticketon.support.MariaDbJpaTestSupport;

/** 포인트 잔액과 이력(point_history)이 실제 DB 에서 함께 맞는지, 같은 예매를 두 번 복구하지 않는지 확인한다. */
@Import(MemberPointService.class)
class MemberPointServiceIT extends MariaDbJpaTestSupport {

    private static final long MEMBER_ID = 1L;
    private static final long BOOKING_ID = 10L;
    private static final long INITIAL_BALANCE = 5000L;

    @Autowired
    private MemberPointService memberPointService;
    @Autowired
    private AdminPointHistoryRepository adminPointHistoryRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("""
                INSERT INTO member (member_id, login_id, password, nickname, point_balance)
                VALUES (?, 'point1', 'x', 'x', ?)
                """, MEMBER_ID, INITIAL_BALANCE);
        jdbcTemplate.update("""
                INSERT INTO booking (booking_id, booking_number, member_id, schedule_id, status,
                                     total_amount, point_used, final_amount, created_at, updated_at)
                VALUES (?, 'POINT-IT-1', ?, 1, 'CONFIRMED', 10000, 3000, 7000, NOW(3), NOW(3))
                """, BOOKING_ID, MEMBER_ID);
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("DELETE FROM point_history");
        jdbcTemplate.update("DELETE FROM booking");
        jdbcTemplate.update("DELETE FROM member");
    }

    @Test
    @DisplayName("같은 예매를 두 번 복구해도 잔액은 한 번만 늘고 REFUND 이력은 한 줄이다")
    void restore_isIdempotentPerBooking() {
        assertThat(memberPointService.restore(MEMBER_ID, BOOKING_ID, 3000, "복구")).isTrue();
        assertThat(memberPointService.restore(MEMBER_ID, BOOKING_ID, 3000, "복구")).isFalse();

        assertThat(balance()).isEqualTo(INITIAL_BALANCE + 3000);
        assertThat(histories()).extracting(History::type, History::amount, History::balanceAfter)
                .containsExactly(tuple("REFUND", 3000L, INITIAL_BALANCE + 3000));
    }

    @Test
    @DisplayName("사용한 뒤 복구하면 잔액이 원래대로 돌아오고, 이력 두 줄의 balance_after 가 그때의 잔액과 같다")
    void useThenRestore_keepsHistoryInSyncWithBalance() {
        memberPointService.use(MEMBER_ID, BOOKING_ID, 3000, "사용");
        long balanceAfterUse = balance();
        memberPointService.restore(MEMBER_ID, BOOKING_ID, 3000, "복구");
        long balanceAfterRestore = balance();

        assertThat(balanceAfterUse).isEqualTo(INITIAL_BALANCE - 3000);
        assertThat(balanceAfterRestore).isEqualTo(INITIAL_BALANCE);
        assertThat(histories()).extracting(History::type, History::amount, History::balanceAfter)
                .containsExactly(
                        tuple("USE", -3000L, balanceAfterUse),
                        tuple("REFUND", 3000L, balanceAfterRestore));
    }

    @Test
    @DisplayName("회원·관리자 포인트 내역은 저장 순서가 아니라 날짜 최신순이고, 같은 시각이면 나중에 저장한 줄이 위다")
    void histories_areOrderedByDate() {
        insertHistory(1, "2026-12-23 10:00:00");
        insertHistory(2, "2026-12-23 10:00:00");
        insertHistory(3, "2026-11-04 09:00:00"); // 나중에 채운 과거 이력

        assertThat(memberPointService.getMyPoints(MEMBER_ID, 0, 10).histories())
                .extracting(PointHistoryItem::id).containsExactly(2L, 1L, 3L);
        assertThat(adminPointHistoryRepository
                .findByMemberIdOrderByCreatedAtDescPointHistoryIdDesc(MEMBER_ID, PageRequest.of(0, 10)))
                .extracting(PointHistory::getPointHistoryId).containsExactly(2L, 1L, 3L);
    }

    private void insertHistory(long id, String createdAt) {
        jdbcTemplate.update("""
                INSERT INTO point_history (point_history_id, member_id, type, amount, balance_after, created_at)
                VALUES (?, ?, 'ADMIN_GRANT', 100, 100, ?)
                """, id, MEMBER_ID, createdAt);
    }

    private long balance() {
        return jdbcTemplate.queryForObject(
                "SELECT point_balance FROM member WHERE member_id = ?", Long.class, MEMBER_ID);
    }

    private List<History> histories() {
        return jdbcTemplate.query("""
                SELECT type, amount, balance_after FROM point_history
                WHERE member_id = ? AND booking_id = ?
                ORDER BY point_history_id
                """, (rs, rowNum) -> new History(
                rs.getString("type"), rs.getLong("amount"), rs.getLong("balance_after")), MEMBER_ID, BOOKING_ID);
    }

    private record History(String type, long amount, long balanceAfter) { }
}
