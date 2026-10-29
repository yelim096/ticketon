
package kr.co.ticketon.performance.service;

import kr.co.ticketon.performance.entity.Performance;
import kr.co.ticketon.performance.repository.PerformanceRepository;
import kr.co.ticketon.schedule.entity.PerformanceSchedule;
import kr.co.ticketon.schedule.repository.ScheduleRepository;
import kr.co.ticketon.venue.entity.Venue;
import kr.co.ticketon.venue.repository.VenueRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PerformanceService {

    private final PerformanceRepository performanceRepository;
    private final VenueRepository venueRepository;
    private final ScheduleRepository scheduleRepository;

    // 1. 공연 목록 조회 (장르 + 검색어 + 지역 + 정렬)
    public Page<Performance> getPerformances(
            String category,
            String keyword,
            String region,
            String sort,
            Pageable pageable
    ) {
        String normalizedCategory =
                (category == null || category.isBlank())
                        ? null : category.trim();

        String normalizedKeyword =
                (keyword == null || keyword.isBlank())
                        ? null : keyword.trim();

        String normalizedRegion =
                (region == null || region.isBlank())
                        ? null : region.trim();

        System.out.println("========== 공연 목록 검색 ==========");
        System.out.println("category = [" + normalizedCategory + "]");
        System.out.println("keyword  = [" + normalizedKeyword + "]");
        System.out.println("region   = [" + normalizedRegion + "]");
        System.out.println("===================================");

        int pageNumber = pageable.getPageNumber();
        int pageSize = pageable.getPageSize();

        String sortType = (sort == null || sort.isBlank())
                ? "latest"
                : sort.trim();

        // 최저가순: 필터링된 전체 결과를 가격순으로 정렬한 뒤 페이지 처리
        if ("priceAsc".equalsIgnoreCase(sortType)) {
            List<Performance> allPerformances =
                    performanceRepository.findActivePerformances(
                            normalizedCategory,
                            normalizedKeyword,
                            normalizedRegion,
                            Pageable.unpaged()
                    ).getContent();

            List<Performance> sorted = allPerformances.stream()
                    .sorted(
                            Comparator.comparingInt(this::getMinimumPrice)
                                    .thenComparing(Performance::getPerformanceId)
                    )
                    .toList();

            int start = (int) Math.min(
                    (long) pageNumber * pageSize,
                    sorted.size()
            );

            int end = (int) Math.min(
                    (long) start + pageSize,
                    sorted.size()
            );

            return new PageImpl<>(
                    sorted.subList(start, end),
                    PageRequest.of(pageNumber, pageSize),
                    sorted.size()
            );
        }

        Sort dbSort;

        switch (sortType.toLowerCase()) {
            case "imminent":
                dbSort = Sort.by(
                        Sort.Direction.ASC,
                        "prfpdfrom"
                );
                break;

            case "latest":
            default:
                dbSort = Sort.by(
                        Sort.Direction.DESC,
                        "createdAt"
                );
                break;
        }

        return performanceRepository.findActivePerformances(
                normalizedCategory,
                normalizedKeyword,
                normalizedRegion,
                PageRequest.of(pageNumber, pageSize, dbSort)
        );
    }

    // pcseguidance에서 가격 숫자를 추출하고 최저 가격 반환
    private int getMinimumPrice(Performance performance) {
        String guidance = performance.getPcseguidance();

        if (guidance == null || guidance.isBlank()) {
            return Integer.MAX_VALUE;
        }

        Pattern pattern = Pattern.compile("([\\d,]+)\\s*원");
        Matcher matcher = pattern.matcher(guidance);

        int minimumPrice = Integer.MAX_VALUE;

        while (matcher.find()) {
            try {
                int price = Integer.parseInt(
                        matcher.group(1).replace(",", "")
                );

                minimumPrice = Math.min(minimumPrice, price);

            } catch (NumberFormatException ignored) {
                // 잘못된 가격 형식은 건너뛴다.
            }
        }

        return minimumPrice;
    }

    // 2. 공연 상세 조회
    public Performance getPerformanceDetail(String performanceId) {
        return performanceRepository.findByIdWithImages(performanceId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "존재하지 않는 공연입니다. ID: " + performanceId
                        )
                );
    }

    // 3. 기간 내 회차 목록 조회
    public List<PerformanceSchedule> getSchedules(
            String performanceId,
            LocalDateTime from,
            LocalDateTime to
    ) {
        LocalDateTime start =
                (from != null) ? from : LocalDateTime.now();

        LocalDateTime end =
                (to != null) ? to : start.plusMonths(1);

        if (end.isBefore(start)) {
            throw new IllegalArgumentException(
                    "조회 종료일은 시작일보다 빠를 수 없습니다."
            );
        }

        // 관리자가 취소한 회차(CANCELLED)는 사용자에게 보이지 않게 뺀다
        return scheduleRepository
                .findByPerformance_PerformanceIdAndStatusNotAndStartAtBetweenOrderByStartAtAsc(
                        performanceId,
                        "CANCELLED",
                        start,
                        end
                );
    }

    // 4. 공연장 정보 조회
    public Venue getVenueDetail(String venueId) {
        return venueRepository.findById(venueId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "존재하지 않는 공연장입니다. ID: " + venueId
                        )
                );
    }


    // 5. 공연 랭킹 조회
    public List<Performance> getRankings(String genre) {
        long startedAt = System.nanoTime();

        String normalizedGenre =
                (genre == null || genre.isBlank())
                        ? null
                        : genre.trim();

        log.info(
                "[RANKING-SERVICE] 조회 시작 | genre={}, thread={}",
                normalizedGenre == null ? "(전체)" : normalizedGenre,
                Thread.currentThread().getName()
        );

        try {
            List<Performance> result;

            if (normalizedGenre != null) {
                log.info(
                        "[RANKING-SERVICE] 장르별 Repository 호출 시작 | genre={}",
                        normalizedGenre
                );

                long repositoryStartedAt = System.nanoTime();

                result = performanceRepository
                        .findTop10ByGenrenmAndPrfStateOrderByCreatedAtDesc(
                                normalizedGenre,
                                "공연중"
                        );

                log.info(
                        "[RANKING-SERVICE] 장르별 Repository 호출 완료 | count={}, elapsedMs={}",
                        result.size(),
                        (System.nanoTime() - repositoryStartedAt) / 1_000_000
                );
            } else {
                log.info(
                        "[RANKING-SERVICE] 전체 랭킹 Repository 호출 시작 | states={}",
                        "공연중"
                );

                long repositoryStartedAt = System.nanoTime();

                result = performanceRepository
                        .findTop10ByPrfStateInOrderByCreatedAtDesc(
                                Collections.singletonList("공연중")
                        );

                log.info(
                        "[RANKING-SERVICE] 전체 랭킹 Repository 호출 완료 | count={}, elapsedMs={}",
                        result.size(),
                        (System.nanoTime() - repositoryStartedAt) / 1_000_000
                );
            }

            log.info(
                    "[RANKING-SERVICE] 조회 완료 | genre={}, count={}, totalElapsedMs={}",
                    normalizedGenre == null ? "(전체)" : normalizedGenre,
                    result.size(),
                    (System.nanoTime() - startedAt) / 1_000_000
            );

            return result;

        } catch (Exception e) {
            log.error(
                    "[RANKING-SERVICE] 조회 실패 | genre={}, elapsedMs={}, message={}",
                    normalizedGenre == null ? "(전체)" : normalizedGenre,
                    (System.nanoTime() - startedAt) / 1_000_000,
                    e.getMessage(),
                    e
            );

            throw e;
        }
    }

}
