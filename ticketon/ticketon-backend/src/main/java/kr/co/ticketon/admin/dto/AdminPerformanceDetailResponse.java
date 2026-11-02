package kr.co.ticketon.admin.dto;

import kr.co.ticketon.performance.entity.Performance;
import kr.co.ticketon.performance.entity.PerformanceImage;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

// 관리자 공연 상세 (이미지 목록 포함). 수정 폼을 채우는 데도 그대로 쓴다
public record AdminPerformanceDetailResponse(
        String performanceId,
        String title,
        String genreName,
        String prfState,
        LocalDate startDate,
        LocalDate endDate,
        String venueId,
        String venueName,
        String placeId,          // 세부 공연장(홀) mt13id (없으면 null)
        String placeName,        // 세부 공연장 이름 (예: 오페라극장)
        LocalDateTime createdAt,
        List<ImageResponse> images,

        // ===== 수정 폼용 (등록 때 입력한 값) =====
        String runtime,
        String age,
        String cast,
        String producer,
        String priceGuidance,
        String timeGuidance,
        String posterUrl,        // POSTER 이미지 주소 (없으면 null)
        boolean editable         // 관리자가 등록한 공연(TO...)만 true → 화면에서 [수정] 버튼 표시
) {
    // 이미지 한 장
    public record ImageResponse(Long imageId, String imageType, String imageUrl, Integer displayOrder) {
        public static ImageResponse from(PerformanceImage image) {
            return new ImageResponse(image.getImageId(), image.getImageType(),
                    image.getImageUrl(), image.getDisplayOrder());
        }
    }

    public static AdminPerformanceDetailResponse from(Performance p, List<PerformanceImage> images,
                                                      String placeName, boolean editable) {
        String posterUrl = images.stream()
                .filter(image -> "POSTER".equals(image.getImageType()))
                .map(PerformanceImage::getImageUrl)
                .findFirst()
                .orElse(null);

        return new AdminPerformanceDetailResponse(
                p.getPerformanceId(),
                p.getPrfnm(),
                p.getGenrenm(),
                p.getPrfState(),
                p.getPrfpdfrom(),
                p.getPrfpdto(),
                p.getVenue() != null ? p.getVenue().getVenueId() : null,
                p.getVenue() != null ? p.getVenue().getFcltynm() : null,
                blankToNull(p.getPrfplccd()),   // placeId  ← 추가
                placeName,                      // placeName ← 추가
                p.getCreatedAt(),
                images.stream().map(ImageResponse::from).toList(),
                p.getPrfruntime(),
                p.getPrfage(),
                p.getPrfcast(),
                p.getEntrpsnmP(),
                p.getPcseguidance(),
                p.getDtguidance(),
                posterUrl,
                editable
        );
    }

    // prfplccd 가 '' 이나 공백으로 저장된 경우도 "홀 없음(null)"으로 맞춘다  ← 추가
    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}