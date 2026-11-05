package kr.co.ticketon.admin.dto;

import kr.co.ticketon.performance.entity.PerformanceImage;

public record AdminPerformanceImageResponse(
        Long imageId,
        String imageType,
        String imageUrl,
        Integer displayOrder
) {

    public static AdminPerformanceImageResponse from(PerformanceImage image) {
        return new AdminPerformanceImageResponse(
                image.getImageId(),
                image.getImageType(),
                image.getImageUrl(),
                image.getDisplayOrder()
        );
    }
}