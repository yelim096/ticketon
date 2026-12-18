package kr.co.ticketon.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.SimpleTransactionStatus;

import kr.co.ticketon.global.scheduling.SchedulerLock;
import kr.co.ticketon.notification.repository.NotificationRepository;

class PerformanceReminderSchedulerTest {

    @Test
    @DisplayName("잠금 → 트랜잭션 시작 → INSERT → 커밋 → 잠금 해제 순서로 실행한다")
    void commitsBeforeUnlock() throws NoSuchMethodException {
        List<String> steps = new ArrayList<>();

        SchedulerLock schedulerLock = mock(SchedulerLock.class);
        when(schedulerLock.runExclusively(any(), any())).thenAnswer(invocation -> {
            steps.add("lock");
            invocation.<Runnable>getArgument(1).run();
            steps.add("unlock");
            return true;
        });
        PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
        when(transactionManager.getTransaction(any())).thenAnswer(invocation -> {
            steps.add("begin");
            return new SimpleTransactionStatus();
        });
        doAnswer(invocation -> steps.add("commit")).when(transactionManager).commit(any());
        NotificationRepository repository = mock(NotificationRepository.class);
        when(repository.insertPerformanceReminders(any(), any(), any())).thenAnswer(invocation -> {
            steps.add("insert");
            return 1;
        });

        new PerformanceReminderScheduler(repository, schedulerLock, transactionManager).sendTomorrowReminders();

        assertThat(steps).containsExactly("lock", "begin", "insert", "commit", "unlock");
        // 바깥에 @Transactional 이 다시 붙으면 커밋이 잠금 해제 뒤로 밀린다
        assertThat(AnnotatedElementUtils.hasAnnotation(
                PerformanceReminderScheduler.class.getMethod("sendTomorrowReminders"), Transactional.class)).isFalse();
    }
}
