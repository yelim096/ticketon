package kr.co.ticketon.admin.dto;

/*
 * 좌석 판매 중지·재개 결과.
 *   requested : 요청한 좌석 수 (중복 제거 후)
 *   changed   : 실제로 상태가 바뀐 좌석 수
 *   skipped   : 그 사이 상태가 바뀌어 건너뛴 좌석 수 (예: 중지하려던 좌석을 회원이 먼저 선점)
 */
public record AdminSeatBlockResponse(
        int requested,
        int changed,
        int skipped
) {
}