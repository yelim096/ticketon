
package kr.co.ticketon.performance.kopis.controller;

import kr.co.ticketon.performance.kopis.service.KopisApiService;
import kr.co.ticketon.performance.kopis.service.KopisSyncCoordinator;
import kr.co.ticketon.performance.kopis.service.KopisSyncCoordinator.JobStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/kopis")
@RequiredArgsConstructor
public class KopisController {

    private final KopisApiService kopisApiService;
    private final KopisSyncCoordinator syncCoordinator;

    @Value("${app.kopis.api.base-url}")
    private String baseUrl;

    @PostMapping("/sync")
    public ResponseEntity<JobStatus> syncData() {
        JobStatus job = syncCoordinator.startManualSync();

        if ("ALREADY_RUNNING".equals(job.status())) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(job);
        }

        return ResponseEntity.accepted().body(job);
    }

    @GetMapping("/sync/status/{jobId}")
    public ResponseEntity<JobStatus> getSyncStatus(
            @PathVariable String jobId
    ) {
        JobStatus job = syncCoordinator.getStatus(jobId);

        if (job == null) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(job);
    }

    @PostMapping("/sync/detail/{mt20id}")
    public ResponseEntity<String> syncSingleDetail(
            @PathVariable String mt20id
    ) {
        if (mt20id == null || !mt20id.matches("PF\\d+")) {
            return ResponseEntity.badRequest()
                    .body("잘못된 공연 ID입니다. 예: PF287053");
        }

        if (!syncCoordinator.beginSingleDetail()) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body("다른 KOPIS 작업이 실행 중입니다. 작업 종료 후 다시 시도하세요.");
        }

        try {
            String cleanBaseUrl = baseUrl == null
                    ? ""
                    : baseUrl.trim().replaceAll("/+$", "");

            if (cleanBaseUrl.isBlank()) {
                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                        .body("KOPIS API 기본 URL 설정을 확인하세요.");
            }

            boolean success = kopisApiService.fetchAndSaveDetail(
                    cleanBaseUrl, mt20id, ""
            );

            if (success) {
                return ResponseEntity.ok("단건 재처리 성공: " + mt20id);
            }

            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body("단건 재처리 실패: " + mt20id
                            + ". 서버 로그와 kopis_ingest_failure 테이블을 확인하세요.");
        } catch (Exception e) {
            System.err.println("[KOPIS 단건 재처리 실패] " + mt20id);
            e.printStackTrace(System.err);

            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("단건 재처리 중 오류가 발생했습니다: " + mt20id);
        } finally {
            syncCoordinator.endSingleDetail();
        }
    }
}
