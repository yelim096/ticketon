package kr.co.ticketon.admin.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.co.ticketon.admin.constant.PointTypeConst;
import kr.co.ticketon.admin.dto.AdminBookingCompensationRequest;
import kr.co.ticketon.admin.dto.AdminPointHistoryResponse;
import kr.co.ticketon.admin.repository.AdminBookingRepository;
import kr.co.ticketon.admin.repository.AdminPointHistoryRepository;
import kr.co.ticketon.booking.entity.Booking;
import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/*
 * 예매 건 보상 포인트 (좌석 파손·시설 문제 등으로 불편을 드린 회원에게).
 *
 * - 실제 지급은 기존 관리자 포인트 지급(AdminPointService)을 그대로 쓴다 → 잔액·이력이 같은 방식으로 저장됨
 * - point_history 에 type=ADMIN_GRANT + booking_id 로 남긴다.
 *   새 type 을 만들지 않은 이유: 회원 포인트 내역(MemberPointService, 곽예림 님)이 모르는 type 은
 *   코드값 그대로 보여 주기 때문 → 회원에게는 "지급 · [예매 보상] 예매번호 · 사유" 로 보인다
 * - 예매 확정(CONFIRMED)·취소(CANCELLED) 건만 가능. 결제 대기·기한 만료 건은 보상할 일이 없다
 * - 같은 예매에 두 번째 지급은 화면에서 한 번 더 확인받고(additional=true) 진행
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminBookingCompensationService {

    private static final String DESCRIPTION_PREFIX = "[예매 보상] ";

    private final AdminBookingRepository bookingRepository;
    private final AdminPointHistoryRepository historyRepository;
    private final AdminPointService pointService;

    /* 이 예매에 지급한 보상 이력 (최신순) */
    public List<AdminPointHistoryResponse> getCompensations(Long bookingId) {
        findBooking(bookingId);   // 없는 예매면 404
        return historyRepository.findByBookingIdAndTypeOrderByPointHistoryIdDesc(bookingId, PointTypeConst.ADMIN_GRANT)
                .stream()
                .map(AdminPointHistoryResponse::from)
                .toList();
    }

    /* 보상 지급 → 저장된 이력 한 줄 */
    @Transactional
    public AdminPointHistoryResponse compensate(Long bookingId, AdminBookingCompensationRequest request) {
        Booking booking = findBooking(bookingId);
        if (booking.getStatus() != BookingStatus.CONFIRMED && booking.getStatus() != BookingStatus.CANCELLED) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_COMPENSABLE);
        }

        // 이 아래 포인트 지급이 영속성 컨텍스트를 비우므로(clearAutomatically) 필요한 값은 먼저 꺼내 둔다
        Long memberId = booking.getMember().getId();
        String description = DESCRIPTION_PREFIX + booking.getBookingNumber() + " · " + request.reason().trim();

        AdminPointHistoryResponse history = pointService.compensate(
                memberId, bookingId, request.amount(), description, request.additional());

        log.info("[예매 보상] bookingId={} memberId={} amount={} additional={}",
                bookingId, memberId, request.amount(), request.additional());
        return history;
    }

    private Booking findBooking(Long bookingId) {
        return bookingRepository.findById(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
    }
}