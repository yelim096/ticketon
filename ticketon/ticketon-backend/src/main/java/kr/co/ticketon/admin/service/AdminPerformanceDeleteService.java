package kr.co.ticketon.admin.service;

import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.co.ticketon.admin.dto.AdminPerformanceDeleteResponse;
import kr.co.ticketon.admin.repository.AdminPerformanceDeleteRepository;
import kr.co.ticketon.admin.repository.AdminPerformanceRepository;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.seat.entity.ScheduleSeatStatus;
import lombok.RequiredArgsConstructor;

/*
 * 관리자 공연 삭제 (잘못 등록했거나 테스트로 만든 공연 정리).
 *
 * 지울 수 있는 경우: 관리자가 등록한 공연(TO...) + 예매가 한 건도 없음 + 지금 선점 중인 좌석 없음
 *  - KOPIS 공연(PF...)은 새벽 동기화가 다시 넣으므로 삭제 불가 (수정 불가와 같은 기준)
 *  - 예매가 있으면(취소·만료 포함) 결제·환불 기록이 연결돼 있어서 삭제 불가 → 회차 취소로 안내
 *
 * 한 트랜잭션: 중간에 하나라도 실패하면 전부 되돌린다
 */
@Service
@RequiredArgsConstructor
public class AdminPerformanceDeleteService {

    private static final String ADMIN_ID_PREFIX = "TO";   // AdminPerformanceService 와 같은 기준

    private final AdminPerformanceRepository performanceRepository;
    private final AdminPerformanceDeleteRepository deleteRepository;

    @Transactional
    public AdminPerformanceDeleteResponse delete(String performanceId) {
        // 1) 관리자 등록 공연인지 → 있는 공연인지
        if (performanceId == null || !performanceId.startsWith(ADMIN_ID_PREFIX)) {
            throw new BusinessException(ErrorCode.PERFORMANCE_NOT_DELETABLE);
        }
        if (!performanceRepository.existsById(performanceId)) {
            throw new BusinessException(ErrorCode.PERFORMANCE_NOT_FOUND);
        }

        // 2) 좌석을 먼저 잠근다 → 검사와 삭제 사이에 누가 좌석을 선점·예매하지 못하게
        deleteRepository.lockSeats(performanceId);

        // 3) 예매 내역 / 선점 중인 좌석이 있으면 삭제 불가
        if (deleteRepository.existsBooking(performanceId)
                || deleteRepository.existsActiveHold(performanceId, ScheduleSeatStatus.HELD, LocalDateTime.now())) {
            throw new BusinessException(ErrorCode.PERFORMANCE_HAS_RESERVATIONS);
        }

        // 4) 자식부터 삭제 (회차 좌석 → 회차 → 알림 → 이미지 → 공연)
        deleteRepository.deleteSeats(performanceId);
        int schedules = deleteRepository.deleteSchedules(performanceId);
        deleteRepository.deleteNotifications(performanceId);
        deleteRepository.deleteImages(performanceId);
        int deleted = deleteRepository.deletePerformance(performanceId);

        // 위에서 확인한 뒤 그 사이에 다른 관리자가 먼저 지운 경우
        if (deleted == 0) {
            throw new BusinessException(ErrorCode.PERFORMANCE_NOT_FOUND);
        }
        return new AdminPerformanceDeleteResponse(performanceId, schedules);
    }
}