package kr.co.ticketon.global.scheduling;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import kr.co.ticketon.support.MariaDbContainerSupport;

/**
 * 실제 MariaDB 의 GET_LOCK 으로 서버 두 대의 경합을 확인한다. (해제 실패 처리는 가짜 연결을 쓰는 SchedulerLockTest)
 * 이름 잠금은 연결에 묶인다. 같은 풀을 쓰면 첫 번째 서버의 연결을 다시 받을 수 있어(같은 연결은 잠금을 또 잡는다) 서버마다 풀을 따로 둔다.
 */
@Timeout(60)
class SchedulerLockMariaDbTest extends MariaDbContainerSupport {

    private HikariDataSource firstPool;
    private HikariDataSource secondPool;
    private SchedulerLock firstServer;
    private SchedulerLock secondServer;
    private ExecutorService executor;

    @BeforeEach
    void setUp() {
        firstPool = createPool();
        secondPool = createPool();
        firstServer = new SchedulerLock(firstPool);
        secondServer = new SchedulerLock(secondPool);
        executor = Executors.newSingleThreadExecutor();
    }

    @AfterEach
    void tearDown() {
        executor.shutdownNow();
        secondPool.close();
        firstPool.close(); // 연결이 끊기므로 실패한 테스트의 잠금도 다음 테스트에 남지 않는다
    }

    @Test
    @DisplayName("첫 번째 서버가 실행 중이면 두 번째 서버는 기다리지 않고 건너뛴다")
    void secondRunnerSkips_whileFirstHolds() throws Exception {
        CountDownLatch firstRunning = new CountDownLatch(1);
        CountDownLatch finishFirst = new CountDownLatch(1);
        Future<Boolean> first = executor.submit(() -> firstServer.runExclusively("t", () -> {
            firstRunning.countDown();
            try {
                finishFirst.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }));
        assertThat(firstRunning.await(10, TimeUnit.SECONDS)).isTrue();

        AtomicInteger secondRuns = new AtomicInteger();
        long startedAt = System.nanoTime();
        boolean secondRan = secondServer.runExclusively("t", secondRuns::incrementAndGet);
        long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
        boolean firstStillRunning = !first.isDone();
        finishFirst.countDown();

        assertThat(secondRan).isFalse();
        assertThat(secondRuns).hasValue(0);
        assertThat(firstStillRunning).isTrue();
        assertThat(elapsedMillis).isLessThan(2000);
        assertThat(first.get(10, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    @DisplayName("첫 번째 서버가 끝나면 두 번째 서버가 실행한다")
    void secondRunnerRuns_afterFirstReleases() {
        assertThat(firstServer.runExclusively("t", () -> { })).isTrue();

        AtomicInteger secondRuns = new AtomicInteger();
        assertThat(secondServer.runExclusively("t", secondRuns::incrementAndGet)).isTrue();
        assertThat(secondRuns).hasValue(1);
    }

    @Test
    @DisplayName("작업이 끝나면 연결이 풀에 살아 있어도 잠금은 남지 않는다")
    void lockIsReleased_onPooledConnection() {
        assertThat(firstServer.runExclusively("t", () -> assertThat(isFree()).isFalse())).isTrue();

        assertThat(isFree()).isTrue();
    }

    private static HikariDataSource createPool() {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(MARIADB.getJdbcUrl());
        config.setUsername(MARIADB.getUsername());
        config.setPassword(MARIADB.getPassword());
        config.setMaximumPoolSize(2);
        return new HikariDataSource(config);
    }

    /** 다른 서버(연결)에서 봤을 때 잠금이 풀려 있는지 */
    private boolean isFree() {
        try (Connection connection = secondPool.getConnection();
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT IS_FREE_LOCK('ticketon:t')")) {
            return result.next() && result.getInt(1) == 1;
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }
}
