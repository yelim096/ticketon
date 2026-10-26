package kr.co.ticketon.admin.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import kr.co.ticketon.admin.constant.PerformanceStateConst;
import kr.co.ticketon.admin.dto.AdminPerformanceCreateRequest;
import kr.co.ticketon.admin.dto.AdminPerformanceDetailResponse;
import kr.co.ticketon.admin.dto.AdminPerformanceResponse;
import kr.co.ticketon.admin.dto.AdminVenueResponse;
import kr.co.ticketon.admin.repository.AdminPerformanceRepository;
import kr.co.ticketon.admin.repository.AdminVenueRepository;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.performance.entity.Performance;
import kr.co.ticketon.performance.entity.PerformanceImage;
import kr.co.ticketon.performance.repository.PerformanceImageRepository;
import kr.co.ticketon.venue.entity.Venue;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminPerformanceService {

    // 관리자가 등록한 공연 ID 앞글자. KOPIS 공연 ID(PF...)와 겹치지 않게 TO(TicketOn)로 시작
    private static final String ADMIN_ID_PREFIX = "TO";

    private final AdminPerformanceRepository performanceRepository;       // 관리자 전용 (검색·상세·ID 생성)
    private final AdminVenueRepository venueRepository;                   // 관리자 전용 (공연장 목록)
    private final PerformanceImageRepository performanceImageRepository;  // 최현이 님 Repository (조회·포스터 저장)

    // save()는 ID를 직접 정하는 엔티티에서 merge(같은 ID가 있으면 덮어쓰기)로 동작하므로,
    // 새 공연은 persist(무조건 INSERT, 같은 ID가 있으면 에러)로 저장한다.
    @PersistenceContext
    private EntityManager entityManager;

    // 목록 (장르·상태·공연명·기간 검색, 빈 값이면 조건 무시)
    public Page<AdminPerformanceResponse> getPerformances(String genre, String state, String keyword,
                                                          LocalDate from, LocalDate to,
                                                          int page, int size) {
        // 시작일이 종료일보다 늦게 들어오면 서로 바꿔서 검색 (사용자 실수 보정)
        if (from != null && to != null && from.isAfter(to)) {
            LocalDate temp = from;
            from = to;
            to = temp;
        }

        PageRequest pageable = PageRequest.of(page, size,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("performanceId")));
        return performanceRepository.search(trim(genre), trim(state), trim(keyword), from, to, pageable)
                .map(AdminPerformanceResponse::from);
    }

    // 상세
    public AdminPerformanceDetailResponse getPerformance(String performanceId) {
        Performance performance = findPerformanceById(performanceId);
        List<PerformanceImage> images = performanceImageRepository.findByPerformanceId(performanceId);
        return AdminPerformanceDetailResponse.from(performance, images);
    }

    // 공연장 목록 (등록 화면 select)
    public List<AdminVenueResponse> getVenues() {
        return venueRepository.findAllByOrderByFcltynmAsc().stream()
                .map(AdminVenueResponse::from)
                .toList();
    }

    // 공연 등록 → 새 공연 ID 반환
    @Transactional
    public String createPerformance(AdminPerformanceCreateRequest request) {
        if (request.endDate().isBefore(request.startDate())) {
            throw new BusinessException(ErrorCode.INVALID_PERFORMANCE_PERIOD);
        }

        Venue venue = venueRepository.findById(request.venueId())
                .orElseThrow(() -> new BusinessException(ErrorCode.VENUE_NOT_FOUND));

        String performanceId = nextPerformanceId();

        Performance performance = Performance.builder()
                .performanceId(performanceId)
                .prfnm(request.title())
                .venue(venue)
                .prfpdfrom(request.startDate())
                .prfpdto(request.endDate())
                .genrenm(request.genre())
                // 상태는 기간으로 자동 계산 (KOPIS와 같은 01/02/03 코드)
                .prfState(PerformanceStateConst.of(request.startDate(), request.endDate(), LocalDate.now()))
                .prfcast(request.cast())
                .prfruntime(request.runtime())
                .prfage(request.age())
                .entrpsnmP(request.producer())
                .pcseguidance(request.priceGuidance())
                .dtguidance(request.timeGuidance())
                .build();
        entityManager.persist(performance);

        // 포스터 주소를 넣었으면 POSTER 이미지로 저장 (사용자 화면은 POSTER 이미지를 포스터로 보여줌)
        if (!request.posterUrl().isEmpty()) {
            performanceImageRepository.save(PerformanceImage.builder()
                    .performanceId(performanceId)
                    .imageType("POSTER")
                    .imageUrl(request.posterUrl())
                    .displayOrder(1)
                    .build());
        }

        return performanceId;
    }

    // 다음 관리자 공연 ID: TO000001, TO000002, ...
    // 두 관리자가 같은 순간에 등록해 ID가 겹치면 persist가 실패해서(덮어쓰지 않음) DATA_CONFLICT로 응답된다
    private String nextPerformanceId() {
        String maxId = performanceRepository.findMaxAdminPerformanceId();
        int next = maxId == null ? 1 : Integer.parseInt(maxId.substring(ADMIN_ID_PREFIX.length())) + 1;
        return ADMIN_ID_PREFIX + String.format("%06d", next);
    }

    private Performance findPerformanceById(String performanceId) {
        return performanceRepository.findById(performanceId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PERFORMANCE_NOT_FOUND));
    }

    // null 이 와도 쿼리의 '' 비교가 동작하도록 빈 문자열로 맞춘다
    private String trim(String value) {
        return value == null ? "" : value.trim();
    }
}