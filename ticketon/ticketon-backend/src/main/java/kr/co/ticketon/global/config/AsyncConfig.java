package kr.co.ticketon.global.config;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * 비동기 작업 설정 (@Async).
 * 인증번호 발송(Gmail SMTP·솔라피)을 요청 처리와 분리해, 메일·문자 서버가 느려도 화면 응답이 늦어지지 않게 한다.
 */
@Configuration
@EnableAsync
public class AsyncConfig {

    public static final String VERIFICATION_EXECUTOR = "verificationExecutor";

    /** 인증번호 발송 전용 스레드 (최대 4개 동시 발송, 대기 200건까지) */
    @Bean(name = VERIFICATION_EXECUTOR)
    public Executor verificationExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(200);
        executor.setThreadNamePrefix("verify-send-");
        // 스레드 4개 + 대기 200건이 모두 차면 요청 스레드에서 직접 보낸다 (응답은 느려지지만 발송 유실·500 오류 없음)
        // 기본값(AbortPolicy)이면 TaskRejectedException 이 커밋 후(afterCommit)에 터져, 인증번호는 저장됐는데 500 이 나갔다
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        // 서버를 끌 때 대기 중인 발송을 마치고 끈다 (최대 30초)
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        return executor;
    }
}
