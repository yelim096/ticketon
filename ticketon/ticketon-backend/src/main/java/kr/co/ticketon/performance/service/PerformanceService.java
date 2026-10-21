package kr.co.ticketon.performance.service;

import kr.co.ticketon.performance.entity.Performance;
import kr.co.ticketon.performance.repository.PerformanceRepository;
import kr.co.ticketon.schedule.entity.PerformanceSchedule;
import kr.co.ticketon.schedule.repository.ScheduleRepository;
import kr.co.ticketon.venue.entity.Venue;
import kr.co.ticketon.venue.repository.VenueRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PerformanceService {

    private final PerformanceRepository performanceRepository;
    private final VenueRepository venueRepository;
    private final ScheduleRepository scheduleRepository;

    // 공연 목록 조회 (검색 및 장르 필터)
    public Page<Performance> getPerformances(String category, String keyword, Pageable pageable) {
        return performanceRepository.findActivePerformances(category, keyword, pageable);
    }

    // 공연 상세 조회 (mt20id가 String이므로 String.valueOf로 안전하게 변환)
    public Performance getPerformanceDetail(String performanceId) {
        return performanceRepository.findById(performanceId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 공연입니다. ID: " + performanceId));
    }

    // 기간 내 회차 목록 조회 (performanceId가 String인 경우 scheduleRepository 조건에 맞게 조정)
    public List<PerformanceSchedule> getSchedules(String performanceId, LocalDateTime from, LocalDateTime to) {
        LocalDateTime start = (from != null) ? from : LocalDateTime.now();
        LocalDateTime end = (to != null) ? to : start.plusMonths(1);
        return scheduleRepository.findByPerformance_PerformanceIdAndStartAtBetween(performanceId, start, end);
    }

    // 공연장 정보 조회 (venueId가 String이므로 String 타입으로 수용)
    public Venue getVenueDetail(String venueId) {
        return venueRepository.findById(venueId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 공연장입니다. ID: " + venueId));
    }

    // 공연 랭킹 목록 조회
    public List<Performance> getRankings(String genre) {
        if (genre != null && !genre.isBlank()) {
            return performanceRepository.findTop10ByGenreNameAndPrfStateOrderByCreatedAtDesc(genre, "공연중");
        }
        return performanceRepository.findTop10ByPrfStateOrderByCreatedAtDesc("공연중");
    }
}