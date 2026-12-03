package kr.co.ticketon.global.exception;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.SQLException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 잠금 예외 → 응답 변환 단위 테스트.
 * 잠금 대기 시간 초과만 503 REQUEST_BUSY, 교착 상태 등 나머지는 지금처럼 409 CONCURRENT_UPDATE.
 */
class GlobalExceptionHandlerLockTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("messages");
        messageSource.setDefaultEncoding("UTF-8");
        messageSource.setFallbackToSystemLocale(false);

        mockMvc = MockMvcBuilders.standaloneSetup(new ThrowingController())
                .setControllerAdvice(new GlobalExceptionHandler(new ErrorMessageResolver(messageSource)))
                .build();
    }

    @Test
    @DisplayName("잠금 대기 초과(SQL 1205) → 503 REQUEST_BUSY")
    void lockWaitTimeoutSql_isRequestBusy() throws Exception {
        mockMvc.perform(get("/lock-wait-sql"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("REQUEST_BUSY"))
                .andExpect(jsonPath("$.message").value("요청이 몰려 잠시 처리하지 못했습니다. 다시 시도해 주세요."));
    }

    @Test
    @DisplayName("Hibernate LockTimeoutException 원인 → 503 REQUEST_BUSY")
    void hibernateLockTimeout_isRequestBusy() throws Exception {
        mockMvc.perform(get("/lock-wait-hibernate"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("REQUEST_BUSY"));
    }

    @Test
    @DisplayName("jakarta.persistence.LockTimeoutException → 503 REQUEST_BUSY")
    void jpaLockTimeout_isRequestBusy() throws Exception {
        mockMvc.perform(get("/lock-wait-jpa"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("REQUEST_BUSY"));
    }

    @Test
    @DisplayName("교착 상태(SQL 1213) → 지금처럼 409 CONCURRENT_UPDATE")
    void deadlock_staysConcurrentUpdate() throws Exception {
        mockMvc.perform(get("/deadlock"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
    }

    @Test
    @DisplayName("원인 없는 PessimisticLockingFailureException → 409 CONCURRENT_UPDATE")
    void plainPessimistic_staysConcurrentUpdate() throws Exception {
        mockMvc.perform(get("/pessimistic"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
    }

    @RestController
    static class ThrowingController {

        @GetMapping("/lock-wait-sql")
        void lockWaitSql() {
            throw new CannotAcquireLockException("lock wait",
                    new SQLException("Lock wait timeout exceeded; try restarting transaction", "HY000", 1205));
        }

        @GetMapping("/lock-wait-hibernate")
        void lockWaitHibernate() {
            throw new CannotAcquireLockException("lock wait",
                    new org.hibernate.exception.LockTimeoutException("lock wait", new SQLException("timeout", "HY000", 1205)));
        }

        @GetMapping("/lock-wait-jpa")
        void lockWaitJpa() {
            throw new jakarta.persistence.LockTimeoutException("lock wait");
        }

        @GetMapping("/deadlock")
        void deadlock() {
            throw new CannotAcquireLockException("deadlock",
                    new SQLException("Deadlock found when trying to get lock", "40001", 1213));
        }

        @GetMapping("/pessimistic")
        void pessimistic() {
            throw new PessimisticLockingFailureException("pessimistic");
        }
    }
}
