package kr.co.ticketon.support;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** 컨테이너 DB 의 버전과 인덱스 구성이 운영과 같은지 확인한다 (다르면 잠금 테스트의 전제가 깨진다). */
class MariaDbSchemaTest extends MariaDbJpaTestSupport {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("MariaDB 10.11 이 뜨고 테이블과 인덱스가 적용된다")
    void containerHasProductionLikeSchema() {
        assertThat(jdbcTemplate.queryForObject("SELECT VERSION()", String.class)).startsWith("10.11");
        assertThat(jdbcTemplate.queryForList("""
                SELECT DISTINCT index_name FROM information_schema.statistics
                WHERE table_schema = DATABASE()
                """, String.class))
                .contains("fk_refresh_token_member", "idx_refresh_token_expires",
                        "idx_member_phone", "idx_member_status_withdrawn", "idx_verification_target");
    }
}
