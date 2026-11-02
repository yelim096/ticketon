package kr.co.ticketon.admin.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import kr.co.ticketon.admin.constant.PerformanceStateConst;
import kr.co.ticketon.admin.dto.AdminPerformanceCreateRequest;
import kr.co.ticketon.admin.dto.AdminPerformanceDetailResponse;
import kr.co.ticketon.admin.dto.AdminPerformanceResponse;
import kr.co.ticketon.admin.dto.AdminVenuePlaceResponse;
import kr.co.ticketon.admin.dto.AdminVenueResponse;
import kr.co.ticketon.admin.repository.AdminPerformanceRepository;
import kr.co.ticketon.admin.repository.AdminScheduleSeatRepository;
import kr.co.ticketon.admin.repository.AdminVenueRepository;
import kr.co.ticketon.admin.repository.AdminVenueSeatRepository;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.performance.entity.Performance;
import kr.co.ticketon.performance.entity.PerformanceImage;
import kr.co.ticketon.performance.repository.PerformanceImageRepository;
import kr.co.ticketon.venue.entity.Venue;
import kr.co.ticketon.admin.constant.ScheduleStatusConst;
import kr.co.ticketon.admin.repository.AdminScheduleRepository;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


import java.util.Objects;
import java.util.Optional;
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
    private final AdminScheduleRepository scheduleRepository;             // 관리자 전용 (공연 수정 때 회차 검사)
    private final AdminVenueSeatRepository venueSeatRepository;           // 관리자 전용 (세부 공연장 목록·이름)
    private final AdminScheduleSeatRepository scheduleSeatRepository;     // 관리자 전용 (회차 좌석이 쓰는 홀)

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
        // 상태: DB 기준은 한글 이름. 예전 코드(01/02/03) 데이터도 함께 찾는다
        String stateName = PerformanceStateConst.toName(trim(state));
        String stateCode = PerformanceStateConst.toCode(stateName);

        return performanceRepository.search(trim(genre), stateName, stateCode, trim(keyword), from, to, pageable)
                .map(AdminPerformanceResponse::from);
    }

    // 상세
    public AdminPerformanceDetailResponse getPerformance(String performanceId) {
        Performance performance = findPerformanceById(performanceId);
        List<PerformanceImage> images = performanceImageRepository.findByPerformanceId(performanceId);
        String placeId = blankToNull(performance.getPrfplccd());
        String placeName = placeId == null ? null : venueSeatRepository.findPlaceName(placeId).orElse(null);
        return AdminPerformanceDetailResponse.from(performance, images, placeName, isAdminPerformance(performanceId));
    }

    // 공연장 목록 (등록 화면 select)
    public List<AdminVenueResponse> getVenues() {
        return venueRepository.findAllByOrderByFcltynmAsc().stream()
                .map(AdminVenueResponse::from)
                .toList();
    }

    // 세부 공연장(홀) 목록 (등록 화면의 두 번째 select)
    public List<AdminVenuePlaceResponse> getPlaces(String venueId) {
        if (!venueRepository.existsById(venueId)) {
            throw new BusinessException(ErrorCode.VENUE_NOT_FOUND);
        }
        return venueSeatRepository.findPlacesWithSeatCount(venueId);
    }

    // 공연 등록 → 새 공연 ID 반환
    @Transactional
    public String createPerformance(AdminPerformanceCreateRequest request) {
        if (request.endDate().isBefore(request.startDate())) {
            throw new BusinessException(ErrorCode.INVALID_PERFORMANCE_PERIOD);
        }

        Venue venue = venueRepository.findById(request.venueId())
                .orElseThrow(() -> new BusinessException(ErrorCode.VENUE_NOT_FOUND));
        String placeId = validatePlace(venue.getVenueId(), request.placeId());

        String performanceId = nextPerformanceId();

        Performance performance = Performance.builder()
                .performanceId(performanceId)
                .prfnm(request.title())
                .venue(venue)
                .prfpdfrom(request.startDate())
                .prfpdto(request.endDate())
                .genrenm(request.genre())
                // 상태는 기간으로 자동 계산 (KOPIS 수집과 같은 한글 이름: 공연예정/공연중/공연완료)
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

        // 홀 코드는 맨 마지막에 저장 (위 INSERT 들이 먼저 flush 된 뒤 UPDATE)
        if (placeId != null) {
            performanceRepository.updatePlaceCode(performanceId, placeId);
        }

        return performanceId;
    }

    /*
     * 공연 수정 → 수정된 상세 반환.
     * 등록과 같은 요청 형식(AdminPerformanceCreateRequest)을 쓰고, 상태는 바뀐 기간으로 다시 계산한다.
     *
     * 막는 경우:
     *  - KOPIS 공연(TO 로 시작하지 않음): 매일 새벽 KOPIS 동기화가 다시 덮어쓰므로 관리자 수정 불가
     *  - 취소되지 않은 회차가 새 기간 밖에 남게 되는 경우 (예: 회차가 12/20 인데 종료일을 12/10 으로)
     *  - 취소되지 않은 회차가 있는데 공연장을 바꾸는 경우 (회차는 원래 공연장 기준으로 만들어져 있음)
     *  - 취소되지 않은 회차가 있는데 세부 공연장(홀)을 바꾸는 경우 (회차 좌석이 원래 홀 배치도로 만들어져 있음)
     *    단, 이 기능 전에 등록해서 홀이 비어 있던 공연은 "회차 좌석이 만들어진 홀"을 고르면 허용 (빈 값 채우기)
     */
    @Transactional
    public AdminPerformanceDetailResponse updatePerformance(String performanceId, AdminPerformanceCreateRequest request) {
        if (!isAdminPerformance(performanceId)) {
            throw new BusinessException(ErrorCode.PERFORMANCE_NOT_EDITABLE);
        }
        Performance performance = findPerformanceById(performanceId);

        if (request.endDate().isBefore(request.startDate())) {
            throw new BusinessException(ErrorCode.INVALID_PERFORMANCE_PERIOD);
        }
        Venue venue = venueRepository.findById(request.venueId())
                .orElseThrow(() -> new BusinessException(ErrorCode.VENUE_NOT_FOUND));
        String placeId = validatePlace(venue.getVenueId(), request.placeId());

        // 회차와 맞는지 검사
        boolean hasActiveSchedule = scheduleRepository.existsActiveSchedule(performanceId, ScheduleStatusConst.CANCELLED);
        boolean venueChanged = performance.getVenue() == null
                || !performance.getVenue().getVenueId().equals(venue.getVenueId());
        if (venueChanged && hasActiveSchedule) {
            throw new BusinessException(ErrorCode.PERFORMANCE_SCHEDULE_CONFLICT);
        }
        String oldPlaceId = blankToNull(performance.getPrfplccd());
        if (hasActiveSchedule && !Objects.equals(oldPlaceId, placeId) && !canFillPlace(performanceId, oldPlaceId, placeId)) {
            throw new BusinessException(ErrorCode.PERFORMANCE_SCHEDULE_CONFLICT);
        }
        if (scheduleRepository.existsActiveOutsidePeriod(performanceId,
                request.startDate().atStartOfDay(), request.endDate().plusDays(1).atStartOfDay(),
                ScheduleStatusConst.CANCELLED)) {
            throw new BusinessException(ErrorCode.PERFORMANCE_SCHEDULE_CONFLICT);
        }

        // 최현이 님 엔티티의 updatePerformance 그대로 사용. 등록 화면에 없는 prfcrew(제작진)는 기존 값 유지
        performance.updatePerformance(
                request.title(),
                venue,
                request.startDate(),
                request.endDate(),
                request.genre(),
                PerformanceStateConst.of(request.startDate(), request.endDate(), LocalDate.now()),
                request.cast(),
                performance.getPrfcrew(),
                request.runtime(),
                request.age(),
                request.producer(),
                request.priceGuidance(),
                request.timeGuidance());

        updatePoster(performanceId, request.posterUrl());

        // 홀 코드는 맨 마지막에 (위 변경을 flush 한 뒤 UPDATE → 영속성 컨텍스트를 비우고 아래에서 새로 조회)
        if (!Objects.equals(oldPlaceId, placeId)) {
            performanceRepository.updatePlaceCode(performanceId, placeId);
        }

        return getPerformance(performanceId);
    }

    /*
     * 포스터: 주소가 있으면 기존 POSTER 를 고치거나 새로 만들고, 비우면 POSTER 를 지운다.
     * (수정 폼에는 지금 포스터 주소가 미리 채워져 있으므로, 빈 칸 = 관리자가 지운 것)
     */
    private void updatePoster(String performanceId, String posterUrl) {
        Optional<PerformanceImage> poster = performanceImageRepository.findByPerformanceId(performanceId).stream()
                .filter(image -> "POSTER".equals(image.getImageType()))
                .findFirst();

        if (posterUrl.isEmpty()) {
            poster.ifPresent(performanceImageRepository::delete);
        } else if (poster.isPresent()) {
            poster.get().updateImageUrl(posterUrl);
        } else {
            performanceImageRepository.save(PerformanceImage.builder()
                    .performanceId(performanceId)
                    .imageType("POSTER")
                    .imageUrl(posterUrl)
                    .displayOrder(1)
                    .build());
        }
    }

    /*
     * 세부 공연장(홀) 검사 → 저장할 홀 ID (홀이 없는 공연시설이면 null).
     *  - 공연시설에 홀이 있으면 반드시 하나 골라야 함 (VENUE_PLACE_REQUIRED)
     *  - 고른 홀이 그 공연시설의 홀이 아니면 VENUE_PLACE_INVALID (공연장을 바꾸고 예전 홀 값이 남은 경우 등)
     */
    private String validatePlace(String venueId, String placeId) {
        List<String> placeIds = venueSeatRepository.findPlaceIds(venueId);
        if (placeIds.isEmpty()) {
            if (placeId != null) {
                throw new BusinessException(ErrorCode.VENUE_PLACE_INVALID);
            }
            return null;
        }
        if (placeId == null) {
            throw new BusinessException(ErrorCode.VENUE_PLACE_REQUIRED);
        }
        if (!placeIds.contains(placeId)) {
            throw new BusinessException(ErrorCode.VENUE_PLACE_INVALID);
        }
        return placeId;
    }

    /*
     * 회차가 있는데 홀 값이 바뀔 때, "비어 있던 홀을 채우는 것"이면 허용.
     * 회차 좌석이 만들어진 홀이 없거나(좌석 없는 회차뿐) 그 홀과 같은 홀을 고른 경우만 true
     */
    private boolean canFillPlace(String performanceId, String oldPlaceId, String newPlaceId) {
        if (oldPlaceId != null || newPlaceId == null) {
            return false;
        }
        List<String> usedPlaces = scheduleSeatRepository.findPlaceIdsOfActiveSchedules(
                performanceId, ScheduleStatusConst.CANCELLED);
        return usedPlaces.isEmpty() || (usedPlaces.size() == 1 && usedPlaces.get(0).equals(newPlaceId));
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    // 관리자가 등록한 공연인지 (ID가 TO 로 시작)
    private boolean isAdminPerformance(String performanceId) {
        return performanceId != null && performanceId.startsWith(ADMIN_ID_PREFIX);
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