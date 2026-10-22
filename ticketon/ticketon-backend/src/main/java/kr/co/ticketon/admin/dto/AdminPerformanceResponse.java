package kr.co.ticketon.admin.dto;

import kr.co.ticketon.performance.entity.Performance;

import java.time.LocalDate;
import java.time.LocalDateTime;

// 관리자 공연 목록 한 줄
public record AdminPerformanceResponse(
        String performanceId,   // mt20id
        String title,
        String genreName,
        String prfState,        // 공연예정 / 공연중 / 공연완료
        LocalDate startDate,
        LocalDate endDate,
        String venueId,
        String venueName,
        LocalDateTime createdAt
) {
    public static AdminPerformanceResponse from(Performance p) {
        return new AdminPerformanceResponse(
                p.getPerformanceId(),
                p.getPrfnm(),
                p.getGenrenm(),
                p.getPrfState(),
                p.getPrfpdfrom(),
                p.getPrfpdto(),
                p.getVenue() != null ? p.getVenue().getVenueId() : null,
                p.getVenue() != null ? p.getVenue().getFcltynm() : null,
                p.getCreatedAt()
        );
    }
}