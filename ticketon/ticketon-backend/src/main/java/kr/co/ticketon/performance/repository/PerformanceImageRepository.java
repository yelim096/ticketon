package kr.co.ticketon.performance.repository;

import kr.co.ticketon.performance.entity.PerformanceImage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface PerformanceImageRepository extends JpaRepository<PerformanceImage, Long> {
    List<PerformanceImage> findByPerformanceId(String performanceId);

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
}