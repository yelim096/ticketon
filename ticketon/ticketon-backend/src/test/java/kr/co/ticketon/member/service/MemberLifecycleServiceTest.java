package kr.co.ticketon.member.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.LongStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

/**
 * 탈퇴 회원 파기 묶음 처리 단위 테스트 (P2-2).
 * JdbcTemplate 은 파기 대상 목록을 메모리로 흉내 내는 가짜로 바꾸고, 트랜잭션 매니저는 커밋 횟수만 센다.
 */
class MemberLifecycleServiceTest {

    private FakeJdbcTemplate jdbcTemplate;
    private PlatformTransactionManager transactionManager;
    private MemberLifecycleService service;

    @BeforeEach
    void setUp() {
        jdbcTemplate = new FakeJdbcTemplate();
        transactionManager = mock(PlatformTransactionManager.class);
        when(transactionManager.getTransaction(any())).thenAnswer(invocation -> new SimpleTransactionStatus());

        service = new MemberLifecycleService(jdbcTemplate, transactionManager);
        ReflectionTestUtils.setField(service, "withdrawnRetentionDays", 365);
    }

    @Test
    @DisplayName("대상 2,500건 → 1,000·1,000·500 세 묶음, 묶음마다 커밋, 합계 2,500")
    void purge2500_inThreeBatches() {
        jdbcTemplate.addTargets(2500);

        int purged = service.purgeWithdrawnMembers();

        assertThat(purged).isEqualTo(2500);
        assertThat(jdbcTemplate.batchSizes).containsExactly(1000, 1000, 500);
        assertThat(jdbcTemplate.preferenceDeletes).isEqualTo(3);
        assertThat(jdbcTemplate.remaining).isEmpty();
        verify(transactionManager, times(3)).commit(any(TransactionStatus.class));
    }

    @Test
    @DisplayName("딱 1,000건이면 두 번째 조회에서 빈 결과를 보고 멈춘다")
    void purgeExactlyOneBatch() {
        jdbcTemplate.addTargets(1000);

        assertThat(service.purgeWithdrawnMembers()).isEqualTo(1000);
        assertThat(jdbcTemplate.batchSizes).containsExactly(1000);
        verify(transactionManager, times(2)).commit(any(TransactionStatus.class));
    }

    @Test
    @DisplayName("대상이 없으면 0, 아무것도 지우지 않는다")
    void purgeNothing() {
        assertThat(service.purgeWithdrawnMembers()).isZero();
        assertThat(jdbcTemplate.batchSizes).isEmpty();
        assertThat(jdbcTemplate.preferenceDeletes).isZero();
    }

    /** 파기 대상 member_id 목록을 들고 SELECT·DELETE·UPDATE 를 흉내 낸다 */
    static class FakeJdbcTemplate extends JdbcTemplate {

        final List<Long> remaining = new ArrayList<>();
        final List<Integer> batchSizes = new ArrayList<>();
        int preferenceDeletes;

        void addTargets(int count) {
            LongStream.rangeClosed(1, count).forEach(remaining::add);
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> List<T> queryForList(String sql, Class<T> elementType, Object... args) {
            int limit = (Integer) args[args.length - 1];
            return (List<T>) new ArrayList<>(remaining.subList(0, Math.min(limit, remaining.size())));
        }

        @Override
        public int update(String sql, Object... args) {
            if (sql.startsWith("DELETE FROM member_preference")) {
                preferenceDeletes++;
                return 0;
            }
            // UPDATE member: args = [password, name, id..., days, password]
            List<Object> ids = Arrays.asList(args).subList(2, args.length - 2);
            remaining.removeAll(ids);
            batchSizes.add(ids.size());
            return ids.size();
        }
    }
}
