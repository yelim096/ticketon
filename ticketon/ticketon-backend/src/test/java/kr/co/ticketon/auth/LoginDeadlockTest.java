package kr.co.ticketon.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import kr.co.ticketon.auth.service.AuthService;
import kr.co.ticketon.auth.token.RefreshToken;
import kr.co.ticketon.auth.token.RefreshTokenRepository;
import kr.co.ticketon.member.repository.MemberRepository;
import kr.co.ticketon.support.MariaDbJpaTestSupport;

/**
 * 인접한 회원끼리 동시에 로그인할 때의 데드락 회귀 테스트 (TokenService.login 의 DELETE → INSERT 순서를 그대로 흉내 낸다).
 *
 * refresh_token 에 회원 1·100 의 행만 있으면, 기록이 없는 33·35 의 DELETE 는 둘 다 (1, 100) 간격을 잠근다.
 * 간격 잠금끼리는 충돌하지 않아 둘 다 통과하고, 이어지는 INSERT 가 서로의 간격 잠금에 막혀 데드락(1213)이 난다.
 */
class LoginDeadlockTest extends MariaDbJpaTestSupport {

    private static final int MARIADB_DEADLOCK = 1213;
    private static final int WAIT_SECONDS = 10;
    private static final int REPEAT = 20;

    @Autowired
    private MemberRepository memberRepository;
    @Autowired
    private RefreshTokenRepository refreshTokenRepository;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private ExecutorService executor;

    @BeforeEach
    void setUp() {
        executor = Executors.newFixedThreadPool(2);
        for (long memberId : new long[] {1, 33, 35, 100}) {
            jdbcTemplate.update("INSERT INTO member (member_id, login_id, password, nickname) VALUES (?, ?, 'x', 'x')",
                    memberId, "deadlock" + memberId);
        }
    }

    @AfterEach
    void tearDown() {
        executor.shutdownNow();
        jdbcTemplate.execute("TRUNCATE TABLE refresh_token");
        jdbcTemplate.update("DELETE FROM member");
    }

    @Test
    @Timeout(60)
    @DisplayName("재현 조건 확인: REPEATABLE READ 면 인접 회원 동시 로그인이 데드락(1213)으로 실패한다")
    void repeatableRead_reproducesDeadlock() throws Exception {
        List<Throwable> failures = loginConcurrently(Isolation.REPEATABLE_READ);

        assertThat(failures).isNotEmpty().allMatch(LoginDeadlockTest::isDeadlock);
    }

    @Test
    @Timeout(120)
    @DisplayName("AuthService.login 의 격리 수준이면 인접 회원 동시 로그인이 모두 성공한다 (20회)")
    void loginIsolation_noDeadlock() throws Exception {
        for (Isolation isolation : loginIsolations()) {
            for (int i = 1; i <= REPEAT; i++) {
                assertThat(loginConcurrently(isolation)).as("격리 수준 %s, %d회차", isolation, i).isEmpty();
                assertThat(countTokens(33)).isEqualTo(1);
                assertThat(countTokens(35)).isEqualTo(1);
            }
        }
    }

    /** AuthService.login 에 실제로 붙은 격리 수준 (오버로드가 여러 개라 모두 본다). 어노테이션을 지우면 DEFAULT 가 되어 테스트가 실패한다 */
    private static Set<Isolation> loginIsolations() {
        Set<Isolation> isolations = Arrays.stream(AuthService.class.getDeclaredMethods())
                .filter(method -> method.getName().equals("login"))
                .map(method -> AnnotatedElementUtils.findMergedAnnotation(method, Transactional.class))
                .map(transactional -> transactional == null ? Isolation.DEFAULT : transactional.isolation())
                .collect(Collectors.toSet());
        assertThat(isolations).isNotEmpty();
        return isolations;
    }

    /** 회원 33·35 가 동시에 로그인한다. 실패한 스레드의 예외를 모아 돌려준다 */
    private List<Throwable> loginConcurrently(Isolation isolation) throws Exception {
        // DELETE 대신 TRUNCATE: 지운 행의 흔적이 인덱스에 남아 있으면 간격이 나뉘어 재현 조건이 달라질 수 있다
        jdbcTemplate.execute("TRUNCATE TABLE refresh_token");
        for (long memberId : new long[] {1, 100}) {
            jdbcTemplate.update("INSERT INTO refresh_token (member_id, token_value, expires_at) "
                    + "VALUES (?, ?, NOW() + INTERVAL 1 DAY)", memberId, "seed" + memberId);
        }

        CyclicBarrier bothDeleted = new CyclicBarrier(2);
        List<Future<?>> logins = new ArrayList<>();
        for (long memberId : new long[] {33, 35}) {
            logins.add(executor.submit(() -> login(memberId, isolation, bothDeleted)));
        }

        List<Throwable> failures = new ArrayList<>();
        for (Future<?> login : logins) {
            try {
                login.get(WAIT_SECONDS * 2, TimeUnit.SECONDS);
            } catch (ExecutionException e) {
                failures.add(e.getCause());
            }
        }
        return failures;
    }

    private void login(long memberId, Isolation isolation, CyclicBarrier bothDeleted) {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        transaction.setIsolationLevel(isolation.value());
        transaction.executeWithoutResult(status -> {
            refreshTokenRepository.deleteAllByMemberId(memberId);
            try {
                bothDeleted.await(WAIT_SECONDS, TimeUnit.SECONDS); // 둘 다 DELETE 를 마친 뒤에 INSERT
            } catch (Exception e) {
                throw new IllegalStateException("상대 스레드가 DELETE 를 마치지 못함", e);
            }
            refreshTokenRepository.save(new RefreshToken(
                    memberRepository.getReferenceById(memberId), LocalDateTime.now().plusDays(14)));
        });
    }

    private int countTokens(long memberId) {
        return Objects.requireNonNull(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM refresh_token WHERE member_id = ?", Integer.class, memberId));
    }

    private static boolean isDeadlock(Throwable e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sqlException && sqlException.getErrorCode() == MARIADB_DEADLOCK) {
                return true;
            }
        }
        return false;
    }
}
