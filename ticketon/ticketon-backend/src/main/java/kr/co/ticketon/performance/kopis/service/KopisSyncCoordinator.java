
package kr.co.ticketon.performance.kopis.service;

import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
@RequiredArgsConstructor
public class KopisSyncCoordinator {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final KopisApiService kopisApiService;

    private final ExecutorService executor =
            Executors.newSingleThreadExecutor(r -> {
                Thread thread = new Thread(r, "kopis-sync-worker");
                thread.setDaemon(false);
                return thread;
            });

    private final AtomicBoolean operationRunning = new AtomicBoolean(false);

    private final Map<String, MutableJob> jobs = new ConcurrentHashMap<>();

    public record JobStatus(
            String jobId,
            String status,
            String message,
            LocalDateTime startedAt,
            LocalDateTime completedAt,
            Integer completedUpdated,
            Integer processedCount
    ) {}

    private static class MutableJob {
        volatile String status = "QUEUED";
        volatile String message = "동기화 작업 대기 중";
        volatile LocalDateTime startedAt;
        volatile LocalDateTime completedAt;
        volatile Integer completedUpdated;
        volatile Integer processedCount;

        JobStatus snapshot(String jobId) {
            return new JobStatus(
                    jobId, status, message, startedAt, completedAt,
                    completedUpdated, processedCount
            );
        }
    }

    public JobStatus startManualSync() {
        return startSync("관리자 수동 동기화");
    }

    private JobStatus startSync(String source) {
        if (!operationRunning.compareAndSet(false, true)) {
            return new JobStatus(
                    null, "ALREADY_RUNNING",
                    "다른 KOPIS 작업이 실행 중입니다. 기존 작업이 끝난 후 다시 시도하세요.",
                    null, null, null, null
            );
        }

        String jobId = UUID.randomUUID().toString();
        MutableJob job = new MutableJob();
        jobs.put(jobId, job);

        try {
            executor.execute(() -> {
                job.status = "RUNNING";
                job.message = source + " 실행 중";
                job.startedAt = LocalDateTime.now(SEOUL);

                try {
                    int completedUpdated =
                            kopisApiService.updateCompletedPerformances();

                    int processedCount =
                            kopisApiService.fetchAndSaveArtsCenterPerformances();

                    job.completedUpdated = completedUpdated;
                    job.processedCount = processedCount;
                    job.status = "SUCCEEDED";
                    job.message = "KOPIS 동기화 작업이 종료되었습니다.";
                } catch (Exception e) {
                    job.status = "FAILED";
                    job.message = "KOPIS 동기화 중 오류가 발생했습니다. 서버 로그를 확인하세요.";
                    System.err.println("[KOPIS 동기화 작업 실패] jobId=" + jobId);
                    e.printStackTrace(System.err);
                } finally {
                    job.completedAt = LocalDateTime.now(SEOUL);
                    operationRunning.set(false);
                }
            });
        } catch (Exception e) {
            jobs.remove(jobId);
            operationRunning.set(false);
            throw e;
        }

        return job.snapshot(jobId);
    }

    public JobStatus getStatus(String jobId) {
        MutableJob job = jobs.get(jobId);
        return job == null ? null : job.snapshot(jobId);
    }

    public boolean beginSingleDetail() {
        return operationRunning.compareAndSet(false, true);
    }

    public void endSingleDetail() {
        operationRunning.set(false);
    }

    @Scheduled(cron = "0 0 3 * * *", zone = "Asia/Seoul")
    public void autoSyncPerformances() {
        JobStatus job = startSync("매일 오전 3시 자동 동기화");

        if ("ALREADY_RUNNING".equals(job.status())) {
            System.out.println("[KOPIS 자동 동기화 생략] " + job.message());
        } else {
            System.out.println("[KOPIS 자동 동기화 예약] jobId=" + job.jobId());
        }
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdown();
    }
}
