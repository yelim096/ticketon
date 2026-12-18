package kr.co.ticketon.auth.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.sql.SQLException;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import kr.co.ticketon.global.exception.ErrorMessageResolver;
import kr.co.ticketon.global.exception.GlobalExceptionHandler;
import kr.co.ticketon.global.response.ApiResponse;
import kr.co.ticketon.member.repository.VerificationRepository;
import kr.co.ticketon.support.MariaDbJpaTestSupport;

/**
 * FOR UPDATE WAIT 3 이 실제 MariaDB 에서 약 3초 만에 1205 로 끝나고, 그 예외가 503 REQUEST_BUSY 로 바뀌는지 확인한다.
 * (예외 → 응답 변환만 보는 단위 테스트는 GlobalExceptionHandlerLockTest)
 */
class RefreshTokenLockTimeoutTest extends MariaDbJpaTestSupport {

    private static final int MARIADB_LOCK_WAIT_TIMEOUT = 1205;
    private static final long MEMBER_ID = 1L;
    private static final long TOKEN_ID = 1L;
    private static final String TARGET = "lock@example.com";

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;
    @Autowired
    private VerificationRepository verificationRepository;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private ExecutorService executor;

    @BeforeEach
    void setUp() {
        executor = Executors.newSingleThreadExecutor();
        jdbcTemplate.update("INSERT INTO member (member_id, login_id, password, nickname) VALUES (?, 'lock', 'x', 'x')",
                MEMBER_ID);
        jdbcTemplate.update("INSERT INTO refresh_token (refresh_token_id, member_id, token_value, expires_at) "
                + "VALUES (?, ?, 'lock', NOW() + INTERVAL 1 DAY)", TOKEN_ID, MEMBER_ID);
        jdbcTemplate.update("INSERT INTO verification (verification_type, verification_target, verification_code, expires_at) "
                + "VALUES ('EMAIL', ?, 'x', NOW() + INTERVAL 5 MINUTE)", TARGET);
    }

    @AfterEach
    void tearDown() {
        executor.shutdownNow();
        jdbcTemplate.update("DELETE FROM verification");
        jdbcTemplate.update("DELETE FROM refresh_token");
        jdbcTemplate.update("DELETE FROM member");
    }

    @Test
    @Timeout(60)
    @DisplayName("refresh_token 행을 다른 트랜잭션이 쥐고 있으면 약 3초 뒤 503")
    void refreshTokenLock_timesOutInThreeSeconds() throws Exception {
        assertLockWaitTimesOut("refresh_token", () -> refreshTokenRepository.lock(TOKEN_ID));
    }

    @Test
    @Timeout(60)
    @DisplayName("verification 행을 다른 트랜잭션이 쥐고 있으면 약 3초 뒤 503")
    void verificationLock_timesOutInThreeSeconds() throws Exception {
        assertLockWaitTimesOut("verification", () -> verificationRepository.lockLatest("EMAIL", TARGET));
    }

    private void assertLockWaitTimesOut(String table, Supplier<Optional<?>> lock) throws Exception {
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch waiterDone = new CountDownLatch(1);

        Future<?> holder = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            assertThat(lock.get()).isPresent();
            locked.countDown();
            awaitQuietly(waiterDone, 6); // 최대 6초 쥔다. WAIT 3 이 없으면 상대가 6초에 잠금을 얻어 테스트가 실패한다
        }));
        assertThat(locked.await(10, TimeUnit.SECONDS)).as("첫 번째 트랜잭션의 행 잠금").isTrue();

        long startedAt = System.nanoTime();
        Throwable thrown = catchThrowable(
                () -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> lock.get()));
        long waitedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
        waiterDone.countDown();
        holder.get(10, TimeUnit.SECONDS);
        System.out.printf("[잠금 대기] %s: %dms, %s%n", table, waitedMillis,
                thrown == null ? "잠금 획득" : thrown.getClass().getSimpleName());

        assertThat(waitedMillis).as("잠금 대기 시간(ms)").isBetween(2500L, 5000L);
        assertThat(thrown).isInstanceOf(PessimisticLockingFailureException.class);
        assertThat(sqlErrorCode(thrown)).isEqualTo(MARIADB_LOCK_WAIT_TIMEOUT);

        ResponseEntity<ApiResponse<Object>> response = exceptionHandler().handleConcurrentUpdate((RuntimeException) thrown);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    private static void awaitQuietly(CountDownLatch latch, long seconds) {
        try {
            latch.await(seconds, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static int sqlErrorCode(Throwable e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sqlException) {
                return sqlException.getErrorCode();
            }
        }
        return 0;
    }

    private static GlobalExceptionHandler exceptionHandler() {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("messages");
        messageSource.setDefaultEncoding("UTF-8");
        return new GlobalExceptionHandler(new ErrorMessageResolver(messageSource));
    }
}
