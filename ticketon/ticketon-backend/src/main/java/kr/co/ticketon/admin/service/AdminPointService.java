package kr.co.ticketon.admin.service;

import java.time.LocalDateTime;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.web.PagedModel;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.co.ticketon.admin.constant.PointTypeConst;
import kr.co.ticketon.admin.dto.AdminMemberPointResponse;
import kr.co.ticketon.admin.dto.AdminPointHistoryResponse;
import kr.co.ticketon.admin.dto.AdminPointRequest;
import kr.co.ticketon.admin.entity.PointHistory;
import kr.co.ticketon.admin.repository.AdminMemberPointRepository;
import kr.co.ticketon.admin.repository.AdminPointHistoryRepository;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.member.entity.Member;
import kr.co.ticketon.member.entity.MemberStatus;
import lombok.RequiredArgsConstructor;

/*
 * 관리자 포인트 지급·회수·이력 조회.
 * 잔액(member.point_balance)을 바꾸고, 같은 트랜잭션에서 이력(point_history)을 한 줄 남긴다
 * → 둘 중 하나만 저장되는 일이 없다.
 */
@Service
@RequiredArgsConstructor
public class AdminPointService {

    private final AdminMemberPointRepository memberRepository;
    private final AdminPointHistoryRepository historyRepository;
    private final AdminNotificationPublisher notificationPublisher;   // 회원 알림 (커밋 뒤 저장)

    /* 현재 잔액 + 이력 (최신순) */
    @Transactional(readOnly = true)
    public AdminMemberPointResponse getPoints(Long memberId, int page, int size) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));

        Page<AdminPointHistoryResponse> histories = historyRepository
                .findByMemberIdOrderByCreatedAtDescPointHistoryIdDesc(memberId, PageRequest.of(page, size))
                .map(AdminPointHistoryResponse::from);

        return new AdminMemberPointResponse(memberId, balanceOf(member), new PagedModel<>(histories));
    }

    /* 지급 */
    @Transactional
    public AdminPointHistoryResponse grant(Long memberId, AdminPointRequest request) {
        return change(memberId, null, request.amount(), PointTypeConst.ADMIN_GRANT, request.reason(), false);
    }

    /* 회수 (잔액보다 많이 뺄 수 없음) */
    @Transactional
    public AdminPointHistoryResponse revoke(Long memberId, AdminPointRequest request) {
        return change(memberId, null, -request.amount(), PointTypeConst.ADMIN_REVOKE, request.reason(), false);
    }

    /*
     * 예매 건 보상 지급 (AdminBookingCompensationService 에서 호출).
     * 지급 이력에 booking_id 를 같이 남기고, 이미 보상한 예매면 additional=true 일 때만 추가 지급한다.
     * 중복 확인은 회원 행을 잠근 "뒤에" 하므로, 두 관리자가 동시에 눌러도 한 명만 통과한다
     */
    @Transactional
    public AdminPointHistoryResponse compensate(Long memberId, Long bookingId, long amount,
                                                String description, boolean additional) {
        return change(memberId, bookingId, amount, PointTypeConst.ADMIN_GRANT, description, !additional);
    }

    // ===================== 내부 메서드 =====================

    private AdminPointHistoryResponse change(Long memberId, Long bookingId, long delta, String type, String reason,
                                             boolean rejectIfCompensated) {
        // 1) 회원을 잠그고 조회 → 지금 읽은 잔액이 변경이 끝날 때까지 그대로 유지된다
        Member member = memberRepository.findByIdForUpdate(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));

        // 2) 탈퇴 회원은 포인트를 주거나 뺄 수 없다
        if (member.getStatus() == MemberStatus.WITHDRAWN) {
            throw new BusinessException(ErrorCode.MEMBER_ALREADY_WITHDRAWN);
        }

        // 3) 예매 보상: 같은 예매에 이미 지급했으면 막는다 (회원 잠금 안에서 확인 → 동시 지급도 한 번만)
        if (bookingId != null && rejectIfCompensated
                && historyRepository.countByBookingIdAndType(bookingId, PointTypeConst.ADMIN_GRANT) > 0) {
            throw new BusinessException(ErrorCode.COMPENSATION_ALREADY_GIVEN);
        }

        // 4) 변경 후 잔액 계산. 음수가 되면(회수가 잔액보다 큼) 막는다
        long balanceAfter = balanceOf(member) + delta;
        if (balanceAfter < 0) {
            throw new BusinessException(ErrorCode.POINT_INSUFFICIENT);
        }

        // 5) 잔액 변경 + 이력 저장 (같은 트랜잭션)
        memberRepository.addPointBalance(memberId, delta, LocalDateTime.now());
        PointHistory history = bookingId == null
                ? PointHistory.byAdmin(memberId, type, delta, balanceAfter, reason.trim())
                : PointHistory.byAdminForBooking(memberId, bookingId, type, delta, balanceAfter, reason.trim());
        historyRepository.save(history);

        // 6) 회원 알림 (커밋 뒤 저장)
        notificationPublisher.pointChanged(memberId, delta, reason.trim());

        return AdminPointHistoryResponse.from(history);
    }

    private long balanceOf(Member member) {
        return member.getPointBalance() == null ? 0L : member.getPointBalance();
    }
}