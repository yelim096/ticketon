package kr.co.ticketon.performance.repository;

import kr.co.ticketon.performance.entity.Performance;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PerformanceRepository extends JpaRepository<Performance, String> {

    // 1. 검색 및 장르 필터 (페이징 목록 조회) - 엔티티 필드명 genrenm, prfnm 사용
// 💡 p.status -> p.prfState, p.category -> p.genrenm 으로 수정
    @Query("SELECT p FROM Performance p WHERE (:category IS NULL OR :category = '' OR p.genrenm = :category) " +
            "AND (:keyword IS NULL OR :keyword = '' OR p.prfnm LIKE %:keyword%)")
    Page<Performance> findActivePerformances(@Param("category") String category,
                                             @Param("keyword") String keyword,
                                             Pageable pageable);

    // 2. 여러 상태값(공연중, 공연예정 등) 랭킹 조회
    @Query("SELECT DISTINCT p FROM Performance p LEFT JOIN FETCH p.images WHERE p.prfState IN :prfStates")
    List<Performance> findTop10ByPrfStateInOrderByCreatedAtDesc(@Param("prfStates") List<String> prfStates);

    // 3. 장르별 + 여러 상태값 랭킹 조회 (genrenm 사용)
    @Query("SELECT DISTINCT p FROM Performance p LEFT JOIN FETCH p.images WHERE p.genrenm = :genreName AND p.prfState IN :prfStates")
    List<Performance> findTop10ByGenrenmAndPrfStateInOrderByCreatedAtDesc(@Param("genreName") String genreName, @Param("prfStates") List<String> prfStates);

    // 4. 상세 조회 (performanceId 및 이미지 페치 조인)
    @Query("SELECT p FROM Performance p LEFT JOIN FETCH p.images WHERE p.performanceId = :id")
    Optional<Performance> findByIdWithImages(@Param("id") String id);

    // 5. 관리자 공연 목록 조회 (공연장 함께 조회)
    @EntityGraph(attributePaths = "venue")
    @Query(value = "SELECT p FROM Performance p " +
            "WHERE (:genre IS NULL OR :genre = '' OR p.genrenm = :genre) " +
            "AND (:keyword IS NULL OR :keyword = '' OR p.prfnm LIKE %:keyword%)",
            countQuery = "SELECT COUNT(p) FROM Performance p " +
                    "WHERE (:genre IS NULL OR :genre = '' OR p.genrenm = :genre) " +
                    "AND (:keyword IS NULL OR :keyword = '' OR p.prfnm LIKE %:keyword%)")
    Page<Performance> searchForAdmin(@Param("genre") String genre,
                                     @Param("keyword") String keyword,
                                     Pageable pageable);
}