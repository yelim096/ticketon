package kr.co.ticketon.admin.dto;

import java.time.LocalDateTime;

import kr.co.ticketon.member.entity.MemberStatus;

/*
 * 의심 예매 조회용 — 회원 한 명의 기간 내 예매 건수 묶음 (JPQL new 로 바로 만든다).
 * count·sum 결과는 Long 으로 나와서 생성자도 Long 으로 받는다
 */
public record AdminSuspiciousCountRow(
        Long memberId,
        String loginId,
        String nickname,
        MemberStatus memberStatus,
        Long bookingCount,       // 예매 시도 (상태 상관없이)
        Long confirmedCount,     // 예매 확정
        Long memberCancelCount,  // 회원이 직접 취소 (관리자·자동 취소는 제외)
        Long expiredCount,       // 결제 기한 만료 (좌석만 잡고 결제 안 함)
        LocalDateTime lastBookingAt
) {
}