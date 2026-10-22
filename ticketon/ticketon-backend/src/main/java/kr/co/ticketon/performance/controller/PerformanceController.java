package kr.co.ticketon.performance.controller;

import kr.co.ticketon.performance.dto.PerformanceResponseDto;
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
@RequestMapping("/api/performances") // 👈 핵심: 클래스 레벨을 /api/performances로 지정
@RequiredArgsConstructor
public class PerformanceController {

    private final PerformanceService performanceService;

    // 1. 공연·전시 목록 조회 -> GET /api/performances
    @GetMapping
    public ResponseEntity<Page<PerformanceResponseDto>> getPerformances(
            @RequestParam(required = false) String genre,
            @RequestParam(required = false) String q,
            @RequestParam(required = false, defaultValue = "latest") String sort, // 👈 sort 파라미터 안전하게 추가
            @PageableDefault(size = 12) Pageable pageable) {

        // 💡 프론트엔드의 정렬 조건(imminent, priceAsc, latest)을 엔티티 필드명으로 안전하게 변환
        String sortBy = "startDate";
        org.springframework.data.domain.Sort.Direction direction = org.springframework.data.domain.Sort.Direction.DESC;

        if ("imminent".equals(sort)) {
            sortBy = "startDate";
            direction = org.springframework.data.domain.Sort.Direction.ASC; // 임박순은 가까운 날짜순 (오름차순)
        } else if ("priceAsc".equals(sort)) {
            sortBy = "startDate"; // TODO: 가격 필드가 있다면 "price"로 변경
            direction = org.springframework.data.domain.Sort.Direction.ASC;
        } else if ("latest".equals(sort)) {
            sortBy = "startDate";
            direction = org.springframework.data.domain.Sort.Direction.DESC; // 최신 등록순은 내림차순
        }

        // 변환된 정렬 조건을 반영한 새로운 Pageable 생성
        pageable = org.springframework.data.domain.PageRequest.of(
                pageable.getPageNumber(),
                pageable.getPageSize(),
                org.springframework.data.domain.Sort.by(direction, sortBy)
        );

        Page<Performance> performances = performanceService.getPerformances(genre, q, pageable);

        // 엔티티 Page를 DTO Page로 안전하게 변환하여 반환
        Page<PerformanceResponseDto> responseDtos = performances.map(PerformanceResponseDto::new);

        return ResponseEntity.ok(responseDtos);
    }

    // 2. 공연 랭킹 조회 -> GET /api/performances/ranking
    @GetMapping("/ranking")
    public ResponseEntity<List<PerformanceResponseDto>> getRankings(
            @RequestParam(required = false, defaultValue = "") String genre) {
        List<Performance> rankings = performanceService.getRankings(genre);
        List<PerformanceResponseDto> responseDtos = rankings.stream()
                .map(PerformanceResponseDto::new)
                .toList();

        return ResponseEntity.ok(responseDtos);
    }

    // 3. 공연 상세 조회 -> GET /api/performances/{id}
    @GetMapping("/{id}")
    public ResponseEntity<Performance> getPerformanceDetail(@PathVariable("id") String id) { // 💡 Long -> String 변경
        Performance performance = performanceService.getPerformanceDetail(id);
        return ResponseEntity.ok(performance);
    }

    // 4. 회차 목록 조회 -> GET /api/performances/{id}/schedules
    @GetMapping("/{id}/schedules")
    public ResponseEntity<List<PerformanceSchedule>> getSchedules(
            @PathVariable("id") String id, // 💡 Long -> String 변경
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {
        List<PerformanceSchedule> schedules = performanceService.getSchedules(id, from, to);
        return ResponseEntity.ok(schedules);
    }

    // 5. 공연장 정보 조회 -> GET /api/performances/venues/{id} 가 아니라
    // 만약 /api/venues/{id} 라면 이 메서드는 별도의 VenueController로 분리하는 것이 좋습니다.
    // 일단 기존 유지를 위해 전체 경로를 쓰고 싶다면 아래처럼 오버라이드 가능합니다.
    @GetMapping("/venues/{id}")
    public ResponseEntity<Venue> getVenueDetail(@PathVariable("id") String venueId) {
        Venue venue = performanceService.getVenueDetail(Long.valueOf(venueId));
        return ResponseEntity.ok(venue);
    }
}