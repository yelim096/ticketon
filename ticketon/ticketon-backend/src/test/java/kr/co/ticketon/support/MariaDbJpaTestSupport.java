package kr.co.ticketon.support;

import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 컨테이너 DB 로 JPA Repository 를 검증하는 테스트의 부모 클래스.
 *
 * - 접속 정보는 @ServiceConnection 이 컨테이너 값으로 바꾼다. 아래 datasource 값은 DB_HOST 등 환경변수 없이 뜨게 하는 자리 채움이며,
 *   연결이 잘못되더라도 .env 의 실제 DB 에 닿지 않게 존재하지 않는 주소를 쓴다.
 * - @DataJpaTest 가 테스트를 감싸는 트랜잭션을 끈다. 여러 스레드가 각자 트랜잭션을 열고 커밋해야 하기 때문이다.
 *   롤백되지 않으므로 데이터 정리는 각 테스트가 한다.
 */
@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:mariadb://unused.invalid/none",
        "spring.datasource.username=unused",
        "spring.datasource.password=unused"
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public abstract class MariaDbJpaTestSupport extends MariaDbContainerSupport {
}
