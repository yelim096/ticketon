package kr.co.ticketon.admin.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import kr.co.ticketon.seat.entity.ScheduleSeatStatus;

/*
 * 회차 좌석 현황의 좌석 한 개 (관리자 좌석 현황 화면).
 *   status        : AVAILABLE 판매 가능 / HELD 선점 중 / BOOKED 예매 완료 / BLOCKED 판매 중지
 *   holdExpiresAt : HELD 일 때 선점 만료 시각 (지났으면 곧 스케줄러가 풀어 줌)
 *   bookingId     : 이 좌석을 가진 결제 대기·예매 확정 예매 (없으면 null)
 *   posX / posY   : 좌석 배치도 좌표 (없는 공연장이면 null → 화면은 열 단위 목록으로 표시)
 *   blockReason / blockedBy / blockedAt : 관리자가 판매 중지한 좌석의 사유·관리자 아이디·일시
 *                                        (BLOCKED 가 아니거나, 회차 취소로 막힌 좌석이면 null)
 * JPQL "select new ..."로 만들어진다 → AdminSeatStatusRepository.findSeatStatus 와 순서·타입을 맞출 것
 */
public record AdminSeatStatusRow(
        Long scheduleSeatId,
        Integer floor,
        String section,
        String rowLabel,
        String seatNumber,
        String seatGrade,
        BigDecimal price,
        boolean wheelchair,
        ScheduleSeatStatus status,
        LocalDateTime holdExpiresAt,
        BigDecimal posX,
        BigDecimal posY,
        Long bookingId,
        String blockReason,
        String blockedBy,
        LocalDateTime blockedAt
) {
}