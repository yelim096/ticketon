package kr.co.ticketon.admin.dto;

/*
 * 장르별 예매 건수.
 * AdminBookingRepository.countByGenre()의 JPQL "select new ..."로 만들어진다 → 파라미터 순서·타입 주의
 */
public record AdminGenreStat(
        String genre,       // performance.genrenm (없으면 null → 서비스에서 '기타'로)
        Long bookingCount
) {
}