
package kr.co.ticketon.performance.controller;

import kr.co.ticketon.performance.entity.Performance;
import kr.co.ticketon.performance.service.PerformanceService;
import kr.co.ticketon.schedule.entity.PerformanceSchedule;
import kr.co.ticketon.venue.entity.Venue;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/performances")
@RequiredArgsConstructor
public class PerformanceController {

    private final PerformanceService performanceService;

    // 1. 공연·전시 목록 조회
    // GET /api/performances?genre=뮤지컬&q=검색어&region=서울특별시&sort=latest
    @GetMapping
    public ResponseEntity<Page<Performance>> getPerformances(
            @RequestParam(required = false) String genre,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String region,
            @RequestParam(defaultValue = "latest") String sort,
            @PageableDefault(size = 12) Pageable pageable
    ) {
        Page<Performance> performances =
                performanceService.getPerformances(
                        genre, q, region, sort, pageable
                );

        return ResponseEntity.ok(performances);
    }

    // 2. 공연 상세 조회
    // GET /api/performances/{id}
    @GetMapping("/{id}")
    public ResponseEntity<Performance> getPerformanceDetail(
            @PathVariable String id
    ) {
        Performance performance =
                performanceService.getPerformanceDetail(id);

        return ResponseEntity.ok(performance);
    }

    // 3. 회차 목록 조회
    // GET /api/performances/{id}/schedules
    @GetMapping("/{id}/schedules")
    public ResponseEntity<List<PerformanceSchedule>> getSchedules(
            @PathVariable String id,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            LocalDateTime from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            LocalDateTime to
    ) {
        List<PerformanceSchedule> schedules =
                performanceService.getSchedules(id, from, to);

        return ResponseEntity.ok(schedules);
    }

    // 4. 공연장 정보 조회
    // 참고: 이 메서드의 실제 경로는 /api/performances/api/venues/{id}
    @GetMapping("/api/venues/{id}")
    public ResponseEntity<Venue> getVenueDetail(
            @PathVariable String id
    ) {
        Venue venue =
                performanceService.getVenueDetail(id);

        return ResponseEntity.ok(venue);
    }

    // 5. 공연 랭킹 조회
    // GET /api/performances/ranking
    @GetMapping("/ranking")
    public ResponseEntity<List<Performance>> getRankings(
            @RequestParam(required = false) String genre
    ) {
        List<Performance> rankings =
                performanceService.getRankings(genre);

        return ResponseEntity.ok(rankings);
    }
}
