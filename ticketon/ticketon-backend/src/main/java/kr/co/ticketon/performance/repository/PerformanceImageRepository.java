
package kr.co.ticketon.performance.repository;

import kr.co.ticketon.performance.entity.PerformanceImage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface PerformanceImageRepository extends JpaRepository<PerformanceImage, Long> {

    List<PerformanceImage> findByPerformanceId(String performanceId);

    // 공연별 특정 이미지 타입을 표시 순서대로 조회
    List<PerformanceImage> findByPerformanceIdAndImageTypeIgnoreCaseOrderByDisplayOrderAscImageIdAsc(
            String performanceId,
            String imageType
    );

    // 공연의 특정 이미지 타입 중 첫 번째 이미지 조회
    Optional<PerformanceImage> findFirstByPerformanceIdAndImageTypeIgnoreCaseOrderByDisplayOrderAscImageIdAsc(
            String performanceId,
            String imageType
    );

    // 특정 공연의 특정 이미지 타입만 삭제
    @Transactional
    void deleteByPerformanceIdAndImageTypeIgnoreCase(
            String performanceId,
            String imageType
    );

    // 여러 공연의 POSTER 이미지를 한 번에 조회
    // 공연별 첫 번째 포스터를 선택할 수 있도록 정렬
    @Query("""
            SELECT pi
            FROM PerformanceImage pi
            WHERE pi.performanceId IN :performanceIds
              AND UPPER(pi.imageType) = 'POSTER'
            ORDER BY pi.performanceId ASC,
                     pi.displayOrder ASC,
                     pi.imageId ASC
            """)
    List<PerformanceImage> findPosterImagesByPerformanceIds(
            @Param("performanceIds") Collection<String> performanceIds
    );

    boolean existsByImageUrl(String imageUrl);

    Optional<PerformanceImage> findByImageIdAndPerformanceId(
            Long imageId,
            String performanceId
    );

    @Query("""
        SELECT COALESCE(MAX(pi.displayOrder), 0)
        FROM PerformanceImage pi
        WHERE pi.performanceId = :performanceId
          AND UPPER(pi.imageType) = UPPER(:imageType)
        """)
    int findMaxDisplayOrder(
            @Param("performanceId") String performanceId,
            @Param("imageType") String imageType
    );
}
