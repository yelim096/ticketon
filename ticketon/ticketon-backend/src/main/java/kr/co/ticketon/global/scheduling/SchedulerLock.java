package kr.co.ticketon.global.scheduling;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import javax.sql.DataSource;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 정해진 시간에 도는 작업을 '서버 한 대에서만' 실행하게 하는 잠금.
 *
 * 서버를 여러 대 띄우면 @Scheduled 작업이 서버마다 같은 시각에 돈다.
 * MariaDB 이름 잠금(GET_LOCK)으로 먼저 잡은 서버만 실행하고, 나머지는 건너뛴다.
 *  - 새 테이블이 필요 없다 (ShedLock 같은 라이브러리·잠금 테이블 없이 DB 기능만 사용)
 *  - 잠금은 잡은 연결이 끊기면 DB 가 자동으로 푼다 → 실행 중 서버가 죽어도 잠금이 남지 않는다
 *  - 대기하지 않는다(timeout 0): 이미 누가 실행 중이면 바로 건너뛴다
 *
 * 작업이 금방 끝나면 시계가 몇 초 늦은 다른 서버가 뒤이어 한 번 더 실행할 수 있다.
 * 지금 작업들(만료 기록 삭제·개인정보 파기)은 두 번 실행돼도 결과가 같아서 문제없다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SchedulerLock {

    private static final String PREFIX = "ticketon:";

    private final DataSource dataSource;

    /**
     * 잠금을 잡으면 task 를 실행하고 풀어 준다. 못 잡으면 실행하지 않는다.
     *
     * @return task 를 실행했으면 true, 다른 서버가 실행 중이라 건너뛰었으면 false
     */
    public boolean runExclusively(String name, Runnable task) {
        String lockName = PREFIX + name;
        // 잠금은 '연결'에 묶이므로 작업이 끝날 때까지 이 연결을 쥐고 있는다 (작업 자체는 다른 연결·트랜잭션으로 실행)
        try (Connection connection = dataSource.getConnection()) {
            if (!acquire(connection, lockName)) {
                log.info("[스케줄] {} — 다른 서버가 실행 중이라 건너뜀", name);
                return false;
            }
            try {
                task.run();
                return true;
            } finally {
                release(connection, lockName);
            }
        } catch (SQLException e) {
            // DB 연결 문제면 이번 회차는 건너뛴다 (다음 날 다시 실행)
            log.error("[스케줄] {} — 잠금을 잡지 못해 건너뜀", name, e);
            return false;
        }
    }

    private boolean acquire(Connection connection, String lockName) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT GET_LOCK(?, 0)")) {
            statement.setString(1, lockName);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() && result.getInt(1) == 1;
            }
        }
    }

    private void release(Connection connection, String lockName) {
        try (PreparedStatement statement = connection.prepareStatement("SELECT RELEASE_LOCK(?)")) {
            statement.setString(1, lockName);
            statement.executeQuery().close();
        } catch (SQLException e) {
            // 풀지 못해도 연결을 닫으면 DB 가 풀어 준다
            log.warn("[스케줄] 잠금 해제 실패 (연결 종료 시 자동 해제): {}", lockName, e);
        }
    }
}
