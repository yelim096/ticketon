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

    // 검색 및 장르 필터 (필요시 상태값 조건도 파라미터로 확장 가능)
    @Query("SELECT p FROM Performance p WHERE (:category IS NULL OR :category = '' OR p.genreName = :category) " +
            "AND (:keyword IS NULL OR :keyword = '' OR p.title LIKE %:keyword%)")
    Page<Performance> findActivePerformances(@Param("category") String category,
                                             @Param("keyword") String keyword,
                                             Pageable pageable);

    // 💡 여러 상태값(공연중, 공연예정 등)을 리스트로 받아 랭킹 조회
    @Query("SELECT DISTINCT p FROM Performance p LEFT JOIN FETCH p.images WHERE p.prfState IN :prfStates")
    List<Performance> findTop10ByPrfStateInOrderByCreatedAtDesc(@Param("prfStates") List<String> prfStates);

    // 💡 장르별 + 여러 상태값 랭킹 조회
    @Query("SELECT DISTINCT p FROM Performance p LEFT JOIN FETCH p.images WHERE p.genreName = :genreName AND p.prfState IN :prfStates")
    List<Performance> findTop10ByGenreNameAndPrfStateInOrderByCreatedAtDesc(@Param("genreName") String genreName, @Param("prfStates") List<String> prfStates);

    @Query("SELECT p FROM Performance p LEFT JOIN FETCH p.images WHERE p.performanceId = :id")
    Optional<Performance> findByIdWithImages(@Param("id") String id);

    List<Performance> findTop10ByGenreNameAndPrfStateOrderByCreatedAtDesc(String genreName, String prfState);

    //관리자 공연 목록 조회(공연장도 함께 조회)
    @EntityGraph(attributePaths = "venue")
    @Query(value = "SELECT p FROM Performance p " +
            "WHERE (:genre IS NULL OR :genre = '' OR p.genreName = :genre) " +
            "AND (:keyword IS NULL OR :keyword = '' OR p.title LIKE %:keyword%)",
            countQuery = "SELECT COUNT(p) FROM Performance p " +
                    "WHERE (:genre IS NULL OR :genre = '' OR p.genreName = :genre) " +
                    "AND (:keyword IS NULL OR :keyword = '' OR p.title LIKE %:keyword%)")
    Page<Performance> searchForAdmin(@Param("genre") String genre,
                                     @Param("keyword") String keyword,
                                     Pageable pageable);
}