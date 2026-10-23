package kr.co.ticketon.admin.service;

import kr.co.ticketon.admin.dto.AdminPerformanceDetailResponse;
import kr.co.ticketon.admin.dto.AdminPerformanceResponse;
import kr.co.ticketon.admin.repository.AdminPerformanceRepository;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.performance.entity.Performance;
import kr.co.ticketon.performance.entity.PerformanceImage;
import kr.co.ticketon.performance.repository.PerformanceImageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


import java.util.List;
import java.time.LocalDate;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminPerformanceService {

    private final AdminPerformanceRepository performanceRepository;       // 관리자 전용 (검색·상세)
    private final PerformanceImageRepository performanceImageRepository;  // 최현이 님 Repository (조회만)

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

    private Performance findPerformanceById(String performanceId) {
        return performanceRepository.findById(performanceId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PERFORMANCE_NOT_FOUND));
    }

    // null 이 와도 쿼리의 '' 비교가 동작하도록 빈 문자열로 맞춘다
    private String trim(String value) {
        return value == null ? "" : value.trim();
    }
}