package kr.co.ticketon.admin.service;

import kr.co.ticketon.admin.dto.AdminPerformanceDetailResponse;
import kr.co.ticketon.admin.dto.AdminPerformanceResponse;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.performance.entity.Performance;
import kr.co.ticketon.performance.entity.PerformanceImage;
import kr.co.ticketon.performance.repository.PerformanceImageRepository;
import kr.co.ticketon.performance.repository.PerformanceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminPerformanceService {

    private final PerformanceRepository performanceRepository;
    private final PerformanceImageRepository performanceImageRepository;

    //목록
    public Page<AdminPerformanceResponse> getPerformances(String genre, String keyword, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return performanceRepository.searchForAdmin(genre, keyword, pageable)
                .map(AdminPerformanceResponse::from);
    }

    //상세
    public AdminPerformanceDetailResponse getPerformance(String performanceId) {
        Performance performance = findPerformanceById(performanceId);
        List<PerformanceImage> images = performanceImageRepository.findByPerformanceId(performanceId);
        return AdminPerformanceDetailResponse.from(performance, images);
    }

    private Performance findPerformanceById(String performanceId) {
        return performanceRepository.findById(performanceId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PERFORMANCE_NOT_FOUND));
    }
}
