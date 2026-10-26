
package kr.co.ticketon.performance.controller;

import kr.co.ticketon.performance.entity.Performance;
import kr.co.ticketon.performance.service.PerformanceService;
import kr.co.ticketon.schedule.entity.PerformanceSchedule;
import kr.co.ticketon.venue.entity.Venue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/performances")
@RequiredArgsConstructor
public class PerformanceController {

    private final PerformanceService performanceService;

    // 1. 공연 목록 조회
    @GetMapping
    public ResponseEntity<Page<Performance>> getPerformances(
            @RequestParam(required = false) String genre,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String region,
            @RequestParam(defaultValue = "latest") String sort,
            @PageableDefault(size = 12) Pageable pageable
    ) {
        long startedAt = System.nanoTime();

        log.info(
                "[PERFORMANCE-CONTROLLER] 목록 조회 시작 | genre={}, q={}, region={}, sort={}, page={}, size={}",
                genre, q, region, sort,
                pageable.getPageNumber(), pageable.getPageSize()
        );

        try {
            Page<Performance> result = performanceService.getPerformances(
                    genre, q, region, sort, pageable
            );

            log.info(
                    "[PERFORMANCE-CONTROLLER] 목록 조회 완료 | count={}, totalElements={}, elapsedMs={}",
                    result.getNumberOfElements(),
                    result.getTotalElements(),
                    elapsedMs(startedAt)
            );

            return ResponseEntity.ok(result);
        } catch (Exception e) {
            log.error(
                    "[PERFORMANCE-CONTROLLER] 목록 조회 실패 | elapsedMs={}",
                    elapsedMs(startedAt), e
            );
            throw e;
        }
    }

    // 2. 공연 상세 조회
    @GetMapping("/{id}")
    public ResponseEntity<Performance> getPerformanceDetail(
            @PathVariable String id
    ) {
        long startedAt = System.nanoTime();

        log.info("[PERFORMANCE-CONTROLLER] 상세 조회 시작 | id={}", id);

        try {
            Performance result = performanceService.getPerformanceDetail(id);

            log.info(
                    "[PERFORMANCE-CONTROLLER] 상세 조회 완료 | id={}, elapsedMs={}",
                    id, elapsedMs(startedAt)
            );

            return ResponseEntity.ok(result);
        } catch (Exception e) {
            log.error(
                    "[PERFORMANCE-CONTROLLER] 상세 조회 실패 | id={}, elapsedMs={}",
                    id, elapsedMs(startedAt), e
            );
            throw e;
        }
    }

    // 3. 회차 목록 조회
    // 프론트엔드 파라미터 startAt, endAt과 이름을 일치시킨다.
    @GetMapping("/{id}/schedules")
    public ResponseEntity<List<PerformanceSchedule>> getSchedules(
            @PathVariable String id,
            @RequestParam(name = "startAt", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            LocalDateTime from,
            @RequestParam(name = "endAt", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            LocalDateTime to
    ) {
        long startedAt = System.nanoTime();

        log.info(
                "[PERFORMANCE-CONTROLLER] 회차 조회 시작 | id={}, startAt={}, endAt={}",
                id, from, to
        );

        try {
            List<PerformanceSchedule> result =
                    performanceService.getSchedules(id, from, to);

            log.info(
                    "[PERFORMANCE-CONTROLLER] 회차 조회 완료 | id={}, count={}, elapsedMs={}",
                    id, result.size(), elapsedMs(startedAt)
            );

            return ResponseEntity.ok(result);
        } catch (Exception e) {
            log.error(
                    "[PERFORMANCE-CONTROLLER] 회차 조회 실패 | id={}, elapsedMs={}",
                    id, elapsedMs(startedAt), e
            );
            throw e;
        }
    }

    // 4. 공연장 정보 조회
    // 현재 실제 경로: /api/performances/api/venues/{id}
    @GetMapping("/api/venues/{id}")
    public ResponseEntity<Venue> getVenueDetail(
            @PathVariable String id
    ) {
        long startedAt = System.nanoTime();

        log.info("[PERFORMANCE-CONTROLLER] 공연장 조회 시작 | id={}", id);

        try {
            Venue result = performanceService.getVenueDetail(id);

            log.info(
                    "[PERFORMANCE-CONTROLLER] 공연장 조회 완료 | id={}, elapsedMs={}",
                    id, elapsedMs(startedAt)
            );

            return ResponseEntity.ok(result);
        } catch (Exception e) {
            log.error(
                    "[PERFORMANCE-CONTROLLER] 공연장 조회 실패 | id={}, elapsedMs={}",
                    id, elapsedMs(startedAt), e
            );
            throw e;
        }
    }

    // 5. 랭킹 조회
    @GetMapping("/ranking")
    public ResponseEntity<List<Performance>> getRankings(
            @RequestParam(required = false) String genre
    ) {
        long startedAt = System.nanoTime();

        log.info(
                "[RANKING-CONTROLLER] 랭킹 조회 요청 | genre={}",
                genre == null || genre.isBlank() ? "(전체)" : genre
        );

        try {
            List<Performance> result = performanceService.getRankings(genre);

            log.info(
                    "[RANKING-CONTROLLER] 랭킹 조회 완료 | genre={}, count={}, elapsedMs={}",
                    genre, result.size(), elapsedMs(startedAt)
            );

            return ResponseEntity.ok(result);
        } catch (Exception e) {
            log.error(
                    "[RANKING-CONTROLLER] 랭킹 조회 실패 | genre={}, elapsedMs={}",
                    genre, elapsedMs(startedAt), e
            );
            throw e;
        }
    }

    private long elapsedMs(long startedAt) {
        return (System.nanoTime() - startedAt) / 1_000_000;
    }
}
