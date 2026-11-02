package kr.co.ticketon.admin.dto;

/*
 * 공연 등록 화면의 "세부 공연장(홀)" select 한 줄.
 *   placeId   : venue_place.mt13id (= performance.prfplccd = venue_seat.venue_id)
 *   name      : 홀 이름 (예: 오페라극장)
 *   seatCount : 사용 중인 좌석 수. 0 이면 좌석 배치도가 없는 홀 → 회차를 만들어도 좌석이 생기지 않음
 */
public record AdminVenuePlaceResponse(
        String placeId,
        String name,
        long seatCount
) {
}