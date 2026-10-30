package kr.co.ticketon.performance.service;

import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.payment.entity.PaymentStatus;
import kr.co.ticketon.payment.repository.PaymentRepository;
import kr.co.ticketon.performance.dto.PerformanceResponseDto;
import kr.co.ticketon.performance.entity.Performance;
import kr.co.ticketon.performance.entity.PerformanceImage;
import kr.co.ticketon.performance.repository.PerformanceImageRepository;
import kr.co.ticketon.performance.repository.PerformanceRepository;
import kr.co.ticketon.schedule.dto.PerformanceScheduleResponseDto;
import kr.co.ticketon.schedule.entity.PerformanceSchedule;
import kr.co.ticketon.schedule.repository.ScheduleRepository;
import kr.co.ticketon.venue.dto.VenueResponseDto;
import kr.co.ticketon.venue.entity.Venue;
import kr.co.ticketon.venue.repository.VenueRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PerformanceService {

    private final PerformanceRepository performanceRepository;
    private final PerformanceImageRepository performanceImageRepository;
    private final VenueRepository venueRepository;
    private final ScheduleRepository scheduleRepository;
    private final PaymentRepository paymentRepository;

    // 1. 공연 목록 조회
    public Page<PerformanceResponseDto> getPerformances(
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

        log.info(
                "[PERFORMANCE-SEARCH] category={}, keyword={}, region={}",
                normalizedCategory,
                normalizedKeyword,
                normalizedRegion
        );

        int pageNumber = pageable.getPageNumber();
        int pageSize = pageable.getPageSize();

        String sortType = (sort == null || sort.isBlank())
                ? "latest"
                : sort.trim();

        // 최저가순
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

            Page<Performance> performancePage = new PageImpl<>(
                    sorted.subList(start, end),
                    PageRequest.of(pageNumber, pageSize),
                    sorted.size()
            );

            List<PerformanceResponseDto> content =
                    toPerformanceDtos(performancePage.getContent());

            return new PageImpl<>(
                    content,
                    performancePage.getPageable(),
                    performancePage.getTotalElements()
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

        Page<Performance> performancePage =
                performanceRepository.findActivePerformances(
                        normalizedCategory,
                        normalizedKeyword,
                        normalizedRegion,
                        PageRequest.of(pageNumber, pageSize, dbSort)
                );

        List<PerformanceResponseDto> content =
                toPerformanceDtos(performancePage.getContent());

        return new PageImpl<>(
                content,
                performancePage.getPageable(),
                performancePage.getTotalElements()
        );
    }

    // 여러 공연의 포스터를 한 번에 조회하고 DTO로 변환
    private List<PerformanceResponseDto> toPerformanceDtos(
            List<Performance> performances
    ) {

        if (performances == null || performances.isEmpty()) {
            return Collections.emptyList();
        }

        // 공연 ID 목록 추출
        List<String> performanceIds = performances.stream()
                .map(Performance::getPerformanceId)
                .toList();

        // 포스터 URL 저장용 Map
        Map<String, String> posterMap = new HashMap<>();

        // 포스터 이미지 일괄 조회
        List<PerformanceImage> posterImages =
                performanceImageRepository.findPosterImagesByPerformanceIds(
                        performanceIds
                );

        // 공연별 첫 번째 포스터 URL 저장
        for (PerformanceImage image : posterImages) {

            posterMap.putIfAbsent(
                    image.getPerformanceId(),
                    image.getImageUrl()
            );
        }

        // 일괄 조회한 포스터 URL을 DTO에 전달
        return performances.stream()
                .map(performance ->
                        new PerformanceResponseDto(
                                performance,
                                posterMap.get(performance.getPerformanceId())
                        )
                )
                .toList();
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
    public PerformanceResponseDto getPerformanceDetail(
            String performanceId
    ) {

        Performance performance =
                performanceRepository.findByIdWithImages(performanceId)
                        .orElseThrow(() ->
                                new IllegalArgumentException(
                                        "존재하지 않는 공연입니다. ID: " + performanceId
                                )
                        );

        // 상세 조회는 기존 이미지 Fetch Join 방식 유지
        return new PerformanceResponseDto(performance);
    }

    // 3. 기간 내 회차 목록 조회
    public List<PerformanceScheduleResponseDto> getSchedules(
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

        // 관리자가 취소한 회차(CANCELLED)는 사용자에게 보이지 않게 제외
        List<PerformanceSchedule> schedules =
                scheduleRepository
                        .findByPerformance_PerformanceIdAndStatusNotAndStartAtBetweenOrderByStartAtAsc(
                                performanceId,
                                "CANCELLED",
                                start,
                                end
                        );

        return schedules.stream()
                .map(PerformanceScheduleResponseDto::new)
                .toList();
    }

    // 4. 공연장 정보 조회
    public VenueResponseDto getVenueDetail(String venueId) {

        Venue venue = venueRepository.findById(venueId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "존재하지 않는 공연장입니다. ID: " + venueId
                        )
                );

        return VenueResponseDto.from(venue);
    }

    // 5. 실제 결제 완료 건수 기준 공연 랭킹 조회
    public List<PerformanceResponseDto> getRankings(String genre) {

        long startedAt = System.nanoTime();

        String normalizedGenre =
                (genre == null || genre.isBlank())
                        ? null
                        : genre.trim();

        // 공연예정, 공연중 상태만 랭킹 대상으로 조회
        List<String> rankingStates = List.of("공연예정", "공연중");

        log.info(
                "[RANKING-SERVICE] 결제 완료 기준 랭킹 조회 시작 | genre={}, states={}",
                normalizedGenre == null ? "(전체)" : normalizedGenre,
                rankingStates
        );

        try {

            // 결제 완료된 예매 건수 기준 상위 10개 공연 ID 조회
            List<Object[]> rankingRows =
                    paymentRepository.findPerformanceRankingByPaidCount(
                            PaymentStatus.PAID,
                            BookingStatus.CONFIRMED,
                            rankingStates,
                            normalizedGenre,
                            PageRequest.of(0, 10)
                    );

            if (rankingRows.isEmpty()) {

                log.info(
                        "[RANKING-SERVICE] 랭킹 결과 없음 | genre={}, elapsedMs={}",
                        normalizedGenre == null ? "(전체)" : normalizedGenre,
                        (System.nanoTime() - startedAt) / 1_000_000
                );

                return Collections.emptyList();
            }

            // 집계 쿼리에서 반환한 공연 ID 순서 유지
            List<String> performanceIds = rankingRows.stream()
                    .map(row -> (String) row[0])
                    .toList();

            // 공연 정보와 공연장 정보를 함께 조회
            Map<String, Performance> performanceMap = new HashMap<>();

            performanceRepository
                    .findAllWithVenueByPerformanceIdIn(performanceIds)
                    .forEach(performance ->
                            performanceMap.put(
                                    performance.getPerformanceId(),
                                    performance
                            )
                    );

            // 집계 쿼리의 순서대로 공연 목록 구성
            List<Performance> performances = performanceIds.stream()
                    .map(performanceMap::get)
                    .filter(performance -> performance != null)
                    .toList();

            // 포스터 일괄 조회 및 DTO 변환
            List<PerformanceResponseDto> result =
                    toPerformanceDtos(performances);

            log.info(
                    "[RANKING-SERVICE] 결제 완료 기준 랭킹 조회 완료 | genre={}, count={}, elapsedMs={}",
                    normalizedGenre == null ? "(전체)" : normalizedGenre,
                    result.size(),
                    (System.nanoTime() - startedAt) / 1_000_000
            );

            return result;

        } catch (Exception e) {

            log.error(
                    "[RANKING-SERVICE] 결제 완료 기준 랭킹 조회 실패 | genre={}, message={}",
                    normalizedGenre == null ? "(전체)" : normalizedGenre,
                    e.getMessage(),
                    e
            );

            throw e;
        }
    }
}