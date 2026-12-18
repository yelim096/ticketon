package kr.co.ticketon.support;

import java.time.Duration;

import org.junit.jupiter.api.BeforeAll;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mariadb.MariaDBContainer;
import org.testcontainers.utility.MountableFile;

/**
 * 실제 MariaDB(운영과 같은 10.11) 컨테이너로 검증하는 테스트의 부모 클래스.
 *
 * - Docker 가 없으면 테스트를 건너뛴다 (팀원 PC 에서 ./gradlew test 가 깨지지 않게). CI 에서는 항상 실행된다.
 * - 컨테이너 하나를 모든 테스트 클래스가 함께 쓴다. @Container 를 붙이면 클래스가 끝날 때마다 컨테이너가 꺼져서,
 *   캐시된 Spring 컨텍스트가 꺼진 DB 를 가리키게 된다 → 직접 한 번만 켜고 JVM 종료 시 Testcontainers 가 정리한다.
 */
@Testcontainers(disabledWithoutDocker = true)
public abstract class MariaDbContainerSupport {

    @ServiceConnection
    protected static final MariaDBContainer MARIADB = new MariaDBContainer("mariadb:10.11")
            .withStartupTimeout(Duration.ofMinutes(2))
            // 이미지가 처음 뜰 때 이름 순서대로 실행한다: 테이블 → 운영에 적용한 2026-12 인덱스
            .withCopyFileToContainer(MountableFile.forClasspathResource("sql/it-schema.sql"),
                    "/docker-entrypoint-initdb.d/01-schema.sql")
            .withCopyFileToContainer(MountableFile.forHostPath("sql/2026-12-auth-indexes.sql"),
                    "/docker-entrypoint-initdb.d/02-auth-indexes.sql");

    @BeforeAll
    static void startContainer() {
        MARIADB.start(); // 이미 켜져 있으면 아무 일도 하지 않는다
    }
}
