package kr.co.ticketon.admin.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import kr.co.ticketon.admin.constant.SuspiciousType;
import kr.co.ticketon.member.entity.MemberStatus;

/** 관리자 의심 예매 모니터링 화면 전체 응답 */
public record AdminSuspiciousResponse(
        LocalDate from,
        LocalDate to,
        List<Rule> rules,          // 화면 위쪽 "판단 기준" 안내
        List<SuspiciousMember> members       // 사유가 1개 이상인 회원 (사유 많은 순 → 예매 시도 많은 순)
) {

    /** 판단 기준 한 줄 */
    public record Rule(
            SuspiciousType type,
            String label,
            int threshold,
            String description
    ) {
        public static Rule of(SuspiciousType type) {
            return new Rule(type, type.getLabel(), type.getThreshold(), type.getDescription());
        }
    }

    /** 의심 회원 한 줄 (회원 엔티티 Member 와 헷갈리지 않게 이름을 다르게 함) */
    public record SuspiciousMember(
            Long memberId,
            String loginId,
            String nickname,
            MemberStatus memberStatus,
            long bookingCount,
            long confirmedCount,
            long memberCancelCount,
            long expiredCount,
            long maxSeatsInSchedule,      // 한 회차에서 가진 좌석 수 최대값 (기준 미만이면 0)
            String maxSeatsPerformance,   // 그 회차의 공연명 (없으면 null)
            LocalDateTime maxSeatsStartAt,// 그 회차 시작 시각 (없으면 null)
            long maxBurstCount,           // 10분 안 최대 예매 시도 수
            LocalDateTime lastBookingAt,
            List<SuspiciousType> reasons
    ) {
    }
}