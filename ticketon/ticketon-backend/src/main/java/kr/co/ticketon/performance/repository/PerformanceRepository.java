package kr.co.ticketon.performance.repository;

import kr.co.ticketon.performance.entity.Performance;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface PerformanceRepository
        extends JpaRepository<Performance, String> {

    // 1. 사용자 공연 목록 조회 (장르 + 검색어 + 지역)
    @EntityGraph(attributePaths = "venue")
    @Query("""
            SELECT p
            FROM Performance p
            WHERE (:category IS NULL OR :category = ''
                   OR p.genrenm = :category)
              AND (:keyword IS NULL OR :keyword = ''
                   OR p.prfnm LIKE %:keyword%)
              AND (:region IS NULL OR :region = ''
                   OR p.venue.area = :region)
              AND (p.performanceId NOT LIKE 'TO%'
                   OR EXISTS (SELECT 1
                                FROM PerformanceSchedule s
                               WHERE s.performance = p
                                 AND s.status <> 'CANCELLED'))
            """)
    Page<Performance> findActivePerformances(
            @Param("category") String category,
            @Param("keyword") String keyword,
            @Param("region") String region,
            Pageable pageable
    );

    // 2. 공연 상세 조회 및 이미지 조회
    @Query("""
            SELECT DISTINCT p
            FROM Performance p
            LEFT JOIN FETCH p.images
            WHERE p.performanceId = :id
            """)
    Optional<Performance> findByIdWithImages(
            @Param("id") String id
    );

    // 3. 공연 중인 공연 최신순 상위 10개
    List<Performance> findTop10ByPrfStateInOrderByCreatedAtDesc(
            List<String> prfStates
    );

    // 4. 특정 장르 및 여러 공연 상태의 상위 10개
    List<Performance>
    findTop10ByGenrenmAndPrfStateInOrderByCreatedAtDesc(
            String genreName,
            List<String> prfStates
    );

    // 5. 특정 장르 및 단일 공연 상태의 상위 10개
    List<Performance>
    findTop10ByGenrenmAndPrfStateOrderByCreatedAtDesc(
            String genreName,
            String prfState
    );

    // 6. 관리자 공연 목록 조회
    @EntityGraph(attributePaths = "venue")
    @Query(
            value = """
                    SELECT p
                    FROM Performance p
                    WHERE (:genre IS NULL OR :genre = ''
                           OR p.genrenm = :genre)
                      AND (:keyword IS NULL OR :keyword = ''
                           OR p.prfnm LIKE %:keyword%)
                    """,
            countQuery = """
                    SELECT COUNT(p)
                    FROM Performance p
                    WHERE (:genre IS NULL OR :genre = ''
                           OR p.genrenm = :genre)
                      AND (:keyword IS NULL OR :keyword = ''
                           OR p.prfnm LIKE %:keyword%)
                    """
    )
    Page<Performance> searchForAdmin(
            @Param("genre") String genre,
            @Param("keyword") String keyword,
            Pageable pageable
    );

    // 7. 공연 ID 목록으로 공연장 정보를 함께 조회
    @EntityGraph(attributePaths = "venue")
    @Query("""
            SELECT p
            FROM Performance p
            WHERE p.performanceId IN :ids
            """)
    List<Performance> findAllWithVenueByPerformanceIdIn(
            @Param("ids") Collection<String> ids
    );
}