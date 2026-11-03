package kr.co.ticketon.admin.dto;

/* 의심 예매 조회용 — 회원 한 명이 한 회차에서 가진 좌석 수 */
public record AdminSuspiciousSeatRow(
        Long memberId,
        Long scheduleId,
        Long seatCount
) {
}