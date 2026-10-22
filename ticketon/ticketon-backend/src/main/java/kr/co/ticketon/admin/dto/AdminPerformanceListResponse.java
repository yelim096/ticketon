package kr.co.ticketon.admin.dto;

import java.time.LocalDate;

/*
 * 관리자 공연 목록 한 줄.
 * AdminPerformanceRepository.search()의 JPQL "select new ..."로 바로 만들어진다.
 * → 생성자 파라미터 순서·타입이 JPQL과 정확히 같아야 한다.
 */
public record AdminPerformanceListResponse(
        String performanceId,   // mt20id
        String performanceName, // prfnm
        String venueName,       // venue.fcltynm (공연장 없으면 null)
        LocalDate startDate,    // prfpdfrom
        LocalDate endDate,      // prfpdto
        String state,           // prfstate (공연예정/공연중/공연완료)
        String genre,           // genrenm
        Long scheduleCount      // 등록된 회차 수
) {
}