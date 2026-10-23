package kr.co.ticketon.performance.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "performance_image")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PerformanceImage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "image_id")
    private Long imageId;

    @Column(name = "mt20id", nullable = false, length = 20)
    private String performanceId;

    @Column(name = "image_type", nullable = false, length = 20)
    private String imageType;

    @Column(name = "image_url", nullable = false, length = 1000)
    private String imageUrl;

    @Column(name = "display_order")
    private Integer displayOrder;

    @Builder
    public PerformanceImage(
            String performanceId,
            String imageType,
            String imageUrl,
            Integer displayOrder
    ) {
        this.performanceId = performanceId;
        this.imageType = imageType;
        this.imageUrl = imageUrl;
        this.displayOrder = displayOrder != null ? displayOrder : 1;
    }

    /**
     * 기존 이미지 URL 갱신
     */
    public void updateImageUrl(String imageUrl) {
        if (imageUrl != null && !imageUrl.isBlank()) {
            this.imageUrl = imageUrl;
        }
    }

    /**
     * 이미지 표시 순서 갱신
     */
    public void updateDisplayOrder(Integer displayOrder) {
        if (displayOrder != null) {
            this.displayOrder = displayOrder;
        }
    }
}