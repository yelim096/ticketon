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

    // 1. 공연·전시 목록 조회 (/api/performances)
    @GetMapping
    public ResponseEntity<Page<Performance>> getPerformances(
            @RequestParam(required = false) String genre,
            @RequestParam(required = false) String q,
            @PageableDefault(size = 12) Pageable pageable) {

        // 'latest' 정렬 요청이 들어올 경우 엔티티에 존재하는 필드(예: startDate 또는 id 등)로 변환
        if (pageable.getSort().isSorted()) {
            pageable = org.springframework.data.domain.PageRequest.of(
                    pageable.getPageNumber(),
                    pageable.getPageSize(),
                    org.springframework.data.domain.Sort.by(
                            pageable.getSort().stream().map(order -> {
                                String property = order.getProperty();
                                // 만약 프론트에서 'latest'를 보낸다면 실제 엔티티 필드명으로 매핑 (예: startDate)
                                if ("latest".equals(property)) {
                                    property = "startDate"; // 혹은 최신순을 나타내는 엔티티 필드명
                                }
                                return new org.springframework.data.domain.Sort.Order(order.getDirection(), property);
                            }).toList()
                    )
            );
        }

        Page<Performance> performances = performanceService.getPerformances(genre, q, pageable);
        return ResponseEntity.ok(performances);
    }

    // 2. 공연 상세 조회 (/api/performances/{id})
    @GetMapping("/{id}")
    public ResponseEntity<Performance> getPerformanceDetail(@PathVariable Long id) {
        Performance performance = performanceService.getPerformanceDetail(String.valueOf(id));
        return ResponseEntity.ok(performance);
    }

    // 3. 회차 목록 조회 (/api/performances/{id}/schedules)
    @GetMapping("/{id}/schedules")
    public ResponseEntity<List<PerformanceSchedule>> getSchedules(
            @PathVariable Long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {
        List<PerformanceSchedule> schedules = performanceService.getSchedules(String.valueOf(id), from, to);
        return ResponseEntity.ok(schedules);
    }

    // 4. 공연장 정보 조회 (/api/venues/{id}) -> 주의: venues는 상단 RequestMapping과 다를 수 있으므로 전체 경로 지정 또는 유지
    @GetMapping("/venues/{id}")
    public ResponseEntity<Venue> getVenueDetail(@PathVariable("id") String venueId) {
        Venue venue = performanceService.getVenueDetail(venueId);
        return ResponseEntity.ok(venue);
    }

    // 공연 랭킹 조회 (/api/performances/ranking)
    @GetMapping("/ranking")
    public ResponseEntity<List<Performance>> getRankings(
            @RequestParam(required = false, defaultValue = "") String genre) {
        List<Performance> rankings = performanceService.getRankings(genre);
        return ResponseEntity.ok(rankings);
    }
}