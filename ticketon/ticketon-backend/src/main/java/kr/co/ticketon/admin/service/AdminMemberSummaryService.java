package kr.co.ticketon.admin.service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.co.ticketon.admin.dto.AdminMemberSummaryResponse;
import kr.co.ticketon.admin.dto.AdminStatusCount;
import kr.co.ticketon.admin.repository.AdminMemberPointRepository;
import kr.co.ticketon.admin.repository.AdminMemberSummaryRepository;
import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.payment.entity.PaymentStatus;
import kr.co.ticketon.support.entity.InquiryStatus;
import lombok.RequiredArgsConstructor;

/*
 * 회원 상세 요약 (예매·결제·문의 숫자). 조회만 한다.
 * 쿼리 5번 (상태별 예매 수 1 + 마지막 예매 1 + 결제 합계 1 + 문의 2) — 회원 한 명이라 가볍다
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminMemberSummaryService {

    /* 누적 결제액에 넣을 결제: 결제 완료 + 결제 후 환불 (순매출 = 결제 - 환불) */
    private static final List<PaymentStatus> PAID_STATUSES = List.of(PaymentStatus.PAID, PaymentStatus.REFUNDED);

    private final AdminMemberPointRepository memberRepository;   // 회원 존재 확인 (관리자 포인트용 Repository 재사용)
    private final AdminMemberSummaryRepository summaryRepository;

    public AdminMemberSummaryResponse getSummary(Long memberId) {
        if (!memberRepository.existsById(memberId)) {
            throw new BusinessException(ErrorCode.MEMBER_NOT_FOUND);
        }

        Map<BookingStatus, Long> byStatus = summaryRepository.countBookingsByStatus(memberId).stream()
                .collect(Collectors.toMap(AdminStatusCount::status, AdminStatusCount::count));
        long total = byStatus.values().stream().mapToLong(Long::longValue).sum();

        return new AdminMemberSummaryResponse(
                memberId,
                total,
                byStatus.getOrDefault(BookingStatus.CONFIRMED, 0L),
                byStatus.getOrDefault(BookingStatus.CANCELLED, 0L),
                summaryRepository.sumNetPaid(memberId, PAID_STATUSES).longValue(),
                summaryRepository.findLastBookingAt(memberId),
                summaryRepository.countInquiries(memberId, null),
                summaryRepository.countInquiries(memberId, InquiryStatus.WAITING));
    }
}