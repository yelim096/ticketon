package kr.co.ticketon.admin.dto;

/*
 * 세부 공연장의 등급별 (사용 중인) 좌석 수.
 * JPQL "select new ..."로 만들어진다 → 파라미터 순서·타입 주의
 */
public record AdminSeatGradeCount(
        String grade,
        Long seatCount
) {
}