package kr.co.ticketon.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import kr.co.ticketon.auth.dto.VerificationDto;
import kr.co.ticketon.auth.service.VerificationService.Purpose;
import kr.co.ticketon.global.config.AsyncConfig;
import kr.co.ticketon.member.entity.Verification;
import kr.co.ticketon.member.entity.VerificationType;
import kr.co.ticketon.member.repository.MemberRepository;
import kr.co.ticketon.member.repository.VerificationRepository;

/**
 * 인증번호 발송 예약 단위 테스트: 발송 풀 거절 처리(P1-3), 문자 하루 할당량 되돌리기(P1-4).
 * 트랜잭션 동기화를 직접 켜고, 커밋·롤백 콜백을 손으로 불러 실제 트랜잭션 흐름을 흉내 낸다.
 */
class VerificationServiceDeliveryTest {

    private static final String EMAIL = "tester@example.com";
    private static final String PHONE = "01012345678";

    private VerificationRepository verificationRepository;
    private VerificationCodeDelivery codeDelivery;
    private VerificationService verificationService;

    @BeforeEach
    void setUp() {
        verificationRepository = mock(VerificationRepository.class);
        MemberRepository memberRepository = mock(MemberRepository.class);
        codeDelivery = mock(VerificationCodeDelivery.class);
        when(verificationRepository.save(any(Verification.class))).thenAnswer(invocation -> invocation.getArgument(0));

        verificationService = new VerificationService(verificationRepository, memberRepository, codeDelivery);
        ReflectionTestUtils.setField(verificationService, "codeValidity", Duration.ofMinutes(5));
        ReflectionTestUtils.setField(verificationService, "resendCooldown", Duration.ofSeconds(60));
        ReflectionTestUtils.setField(verificationService, "sendWindow", Duration.ofHours(1));
        ReflectionTestUtils.setField(verificationService, "maxResend", 5);
        ReflectionTestUtils.setField(verificationService, "maxAttempts", 5);
        ReflectionTestUtils.setField(verificationService, "verifiedValidity", Duration.ofMinutes(30));

        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    @DisplayName("발송 풀 거절(TaskRejectedException)이 커밋 후에 나도 호출자에게 전파되지 않는다")
    void rejectedDelivery_doesNotPropagate() {
        doThrow(new TaskRejectedException("pool full"))
                .when(codeDelivery).deliverAsync(any(), anyString(), anyString());

        VerificationDto result = verificationService.send(Purpose.SIGNUP, emailRequest());

        assertThat(result).isNotNull();
        assertThatCode(this::commit).doesNotThrowAnyException();
        verify(codeDelivery).deliverAsync(eq(VerificationType.EMAIL), eq(EMAIL), anyString());
    }

    @Test
    @DisplayName("커밋 전에는 발송하지 않고, 롤백되면 발송하지 않는다")
    void rollback_doesNotDeliver() {
        verificationService.send(Purpose.SIGNUP, emailRequest());
        verify(codeDelivery, never()).deliverAsync(any(), anyString(), anyString());

        rollback();

        verify(codeDelivery, never()).deliverAsync(any(), anyString(), anyString());
    }

    @Test
    @DisplayName("발송 스레드 풀은 가득 차면 호출 스레드에서 실행한다 (CallerRunsPolicy)")
    void executor_usesCallerRunsPolicy() {
        Executor executor = new AsyncConfig().verificationExecutor();
        try {
            ThreadPoolExecutor pool = ((ThreadPoolTaskExecutor) executor).getThreadPoolExecutor();
            assertThat(pool.getRejectedExecutionHandler()).isInstanceOf(ThreadPoolExecutor.CallerRunsPolicy.class);
        } finally {
            ((ThreadPoolTaskExecutor) executor).shutdown();
        }
    }

    // ----- P1-4: 문자 하루 할당량 -----

    @Test
    @DisplayName("문자 발송 후 롤백되면 하루 할당량 1건을 되돌린다")
    void smsRollback_releasesQuota() {
        ReflectionTestUtils.setField(verificationService, "smsDailyLimit", 300);

        verificationService.send(Purpose.SIGNUP, smsRequest());
        assertThat(smsCountToday()).isEqualTo(1);

        rollback();

        assertThat(smsCountToday()).isZero();
        verify(codeDelivery, never()).deliverAsync(any(), anyString(), anyString());
    }

    @Test
    @DisplayName("문자 발송 후 커밋되면 하루 할당량은 그대로 유지된다")
    void smsCommit_keepsQuota() {
        ReflectionTestUtils.setField(verificationService, "smsDailyLimit", 300);

        verificationService.send(Purpose.SIGNUP, smsRequest());
        commit();

        assertThat(smsCountToday()).isEqualTo(1);
        verify(codeDelivery).deliverAsync(eq(VerificationType.SMS), eq(PHONE), anyString());
    }

    @Test
    @DisplayName("롤백 전에 날짜가 바뀌어 카운터가 초기화됐으면 되돌리지 않는다")
    void smsRollbackAfterDayChange_doesNotRelease() {
        ReflectionTestUtils.setField(verificationService, "smsDailyLimit", 300);
        verificationService.send(Purpose.SIGNUP, smsRequest());

        // 자정이 지나 다른 요청이 새 날짜로 3건을 센 상황
        LocalDate tomorrow = ((LocalDate) ReflectionTestUtils.getField(verificationService, "smsCountDate")).plusDays(1);
        ReflectionTestUtils.setField(verificationService, "smsCountDate", tomorrow);
        ReflectionTestUtils.setField(verificationService, "smsCountToday", 3);

        rollback();

        assertThat(smsCountToday()).isEqualTo(3);
    }

    @Test
    @DisplayName("이메일 발송은 문자 할당량을 쓰지 않는다")
    void email_doesNotUseSmsQuota() {
        ReflectionTestUtils.setField(verificationService, "smsDailyLimit", 300);

        verificationService.send(Purpose.SIGNUP, emailRequest());
        rollback();

        assertThat(smsCountToday()).isZero();
    }

    private int smsCountToday() {
        return (int) ReflectionTestUtils.getField(verificationService, "smsCountToday");
    }

    private VerificationDto smsRequest() {
        VerificationDto request = new VerificationDto();
        ReflectionTestUtils.setField(request, "verificationType", VerificationType.SMS);
        ReflectionTestUtils.setField(request, "verificationTarget", PHONE);
        return request;
    }

    private VerificationDto emailRequest() {
        VerificationDto request = new VerificationDto();
        ReflectionTestUtils.setField(request, "verificationType", VerificationType.EMAIL);
        ReflectionTestUtils.setField(request, "verificationTarget", EMAIL);
        return request;
    }

    /** 커밋 흉내: afterCommit → afterCompletion(COMMITTED) */
    private void commit() {
        List<TransactionSynchronization> synchronizations = TransactionSynchronizationManager.getSynchronizations();
        synchronizations.forEach(TransactionSynchronization::afterCommit);
        synchronizations.forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));
    }

    /** 롤백 흉내: afterCompletion(ROLLED_BACK) */
    private void rollback() {
        TransactionSynchronizationManager.getSynchronizations()
                .forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
    }
}
