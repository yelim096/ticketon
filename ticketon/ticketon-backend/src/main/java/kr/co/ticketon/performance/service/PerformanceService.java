package kr.co.ticketon.performance.service;

import kr.co.ticketon.performance.entity.Performance;
import kr.co.ticketon.performance.repository.PerformanceRepository;
import kr.co.ticketon.schedule.entity.PerformanceSchedule;
import kr.co.ticketon.schedule.repository.ScheduleRepository;
import kr.co.ticketon.venue.entity.Venue;
import kr.co.ticketon.venue.repository.VenueRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PerformanceService {

    private final PerformanceRepository performanceRepository;
    private final VenueRepository venueRepository;
    private final ScheduleRepository scheduleRepository;

    // 1. 공연 목록 조회 (검색 및 장르 필터, 정렬 가공)
    public Page<Performance> getPerformances(String category, String keyword, Pageable pageable) {
        Pageable adjustedPageable = pageable;

        if (pageable != null && pageable.getSort().isSorted()) {
            List<Sort.Order> orders = pageable.getSort().stream().map(order -> {
                String property = order.getProperty();
                if ("latest".equals(property)) {
                    return new Sort.Order(order.getDirection(), "createdAt");
                }
                return order;
            }).collect(Collectors.toList());

            adjustedPageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(orders));
        }

        return performanceRepository.findActivePerformances(category, keyword, adjustedPageable);
    }

    // 2. 공연 상세 조회 (performanceId가 String 타입)
    public Performance getPerformanceDetail(String performanceId) {
        return performanceRepository.findByIdWithImages(performanceId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 공연입니다. ID: " + performanceId));
    }

    // 3. 기간 내 회차 목록 조회 (performanceId가 String 타입)
    public List<PerformanceSchedule> getSchedules(String performanceId, LocalDateTime from, LocalDateTime to) {
        LocalDateTime start = (from != null) ? from : LocalDateTime.now();
        LocalDateTime end = (to != null) ? to : start.plusMonths(1);
        return scheduleRepository.findByPerformance_PerformanceIdAndStartAtBetween(performanceId, start, end);
    }

    // 4. 공연장 정보 조회 (venueId가 String 타입인 경우)
    public Venue getVenueDetail(String venueId) {
        return venueRepository.findById(venueId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 공연장입니다. ID: " + venueId));
    }

    // 5. 공연 랭킹 목록 조회 ('공연중', '공연예정' 상태를 모두 포함, 엔티티 필드 genrenm 반영)
    public List<Performance> getRankings(String genre) {
        List<String> targetStates = Arrays.asList("공연중", "공연예정");

        if (genre != null && !genre.isBlank()) {
            return performanceRepository.findTop10ByGenrenmAndPrfStateInOrderByCreatedAtDesc(genre, targetStates);
        }
        return performanceRepository.findTop10ByPrfStateInOrderByCreatedAtDesc(targetStates);
    }
}