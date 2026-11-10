package kr.co.ticketon.admin.dto;

import java.math.BigDecimal;

/*
 * 회차의 등급별 좌석 수 + 가격 (회차 수정 화면).
 * JPQL "select new ..."로 만들어진다 → 파라미터 순서·타입 주의
 * minPrice ≠ maxPrice 면 같은 등급인데 가격이 섞인 회차 (직접 DB 를 고친 경우 등)
 */
public record AdminScheduleGradePrice(
        String grade,
        Long seatCount,
        BigDecimal minPrice,
        BigDecimal maxPrice
) {
}