package kr.co.ticketon.admin.dto;

import kr.co.ticketon.performance.entity.Performance;
import kr.co.ticketon.performance.entity.PerformanceImage;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

// 관리자 공연 상세 (이미지 목록 포함)
public record AdminPerformanceDetailResponse(
        String performanceId,
        String title,
        String genreName,
        String prfState,
        LocalDate startDate,
        LocalDate endDate,
        String venueId,
        String venueName,
        LocalDateTime createdAt,
        List<ImageResponse> images
) {
    // 이미지 한 장
    public record ImageResponse(Long imageId, String imageType, String imageUrl, Integer displayOrder) {
        public static ImageResponse from(PerformanceImage image) {
            return new ImageResponse(image.getImageId(), image.getImageType(),
                    image.getImageUrl(), image.getDisplayOrder());
        }
    }

    public static AdminPerformanceDetailResponse from(Performance p, List<PerformanceImage> images) {
        return new AdminPerformanceDetailResponse(
                p.getPerformanceId(),
                p.getPrfnm(),
                p.getGenrenm(),
                p.getPrfState(),
                p.getPrfpdfrom(),
                p.getPrfpdto(),
                p.getVenue() != null ? p.getVenue().getVenueId() : null,
                p.getVenue() != null ? p.getVenue().getFcltynm() : null,
                p.getCreatedAt(),
                images.stream().map(ImageResponse::from).toList()
        );
    }
}