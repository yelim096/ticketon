package kr.co.ticketon.global.scheduling;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

/** 실제 HikariCP 풀 + 가짜 DB 연결로 잠금 해제 실패 시 연결이 정말 끊기는지 확인한다. */
class SchedulerLockTest {

    private Connection physical;
    private PreparedStatement releaseStatement;
    private ResultSet acquireResult;
    private HikariDataSource pool;
    private SchedulerLock schedulerLock;

    @BeforeEach
    void setUp() throws SQLException {
        physical = mock(Connection.class);
        when(physical.isValid(anyInt())).thenReturn(true);

        PreparedStatement acquireStatement = mock(PreparedStatement.class);
        acquireResult = mock(ResultSet.class);
        when(physical.prepareStatement("SELECT GET_LOCK(?, 0)")).thenReturn(acquireStatement);
        when(acquireStatement.executeQuery()).thenReturn(acquireResult);
        when(acquireResult.next()).thenReturn(true);
        when(acquireResult.getInt(1)).thenReturn(1);

        releaseStatement = mock(PreparedStatement.class);
        ResultSet releaseResult = mock(ResultSet.class);
        when(physical.prepareStatement("SELECT RELEASE_LOCK(?)")).thenReturn(releaseStatement);
        when(releaseStatement.executeQuery()).thenReturn(releaseResult);

        DataSource driver = mock(DataSource.class);
        when(driver.getConnection()).thenReturn(physical, mock(Connection.class));
        HikariConfig config = new HikariConfig();
        config.setDataSource(driver);
        config.setMaximumPoolSize(1);
        pool = new HikariDataSource(config);
        schedulerLock = new SchedulerLock(pool);
    }

    @AfterEach
    void tearDown() {
        pool.close();
    }

    @Test
    @DisplayName("잠금 해제에 실패하면 연결을 풀에 돌려놓지 않고 실제로 끊는다")
    void releaseFailure_closesPhysicalConnection() throws SQLException {
        // 연결 오류(08xxx)가 아닌 일반 SQL 오류 → Hikari 가 스스로 폐기하지 않는 경우
        when(releaseStatement.executeQuery()).thenThrow(new SQLException("release failed", "HY000"));

        assertThat(schedulerLock.runExclusively("test", () -> { })).isTrue();

        verify(physical, timeout(2000)).close();
    }

    @Test
    @DisplayName("정상 해제면 연결은 풀에 남아 재사용된다")
    void releaseSuccess_keepsConnection() throws SQLException {
        assertThat(schedulerLock.runExclusively("test", () -> { })).isTrue();

        verify(releaseStatement).executeQuery();
        verify(physical, after(300).never()).close();
    }

    @Test
    @DisplayName("다른 서버가 잠금을 쥐고 있으면 작업도 해제도 하지 않는다")
    void lockedByOther_skips() throws SQLException {
        when(acquireResult.getInt(1)).thenReturn(0);
        AtomicInteger runs = new AtomicInteger();

        assertThat(schedulerLock.runExclusively("test", runs::incrementAndGet)).isFalse();

        assertThat(runs).hasValue(0);
        verify(releaseStatement, never()).executeQuery();
    }
}
