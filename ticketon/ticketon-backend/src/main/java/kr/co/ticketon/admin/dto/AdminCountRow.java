package kr.co.ticketon.admin.dto;

/*
 * (ID, 개수) 한 줄 — group by 집계 결과를 받는 용도 (예: 예매별 좌석 수).
 * JPQL "select new ..."로 만들어진다 → 파라미터 순서·타입 주의
 */
public record AdminCountRow(
        Long id,
        Long count
) {
}