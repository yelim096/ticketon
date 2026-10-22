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

@Repository
public interface PerformanceRepository extends JpaRepository<Performance, String> {

    @Query("SELECT p FROM Performance p WHERE (:category IS NULL OR :category = '' OR p.genreName = :category) " +
            "AND (:keyword IS NULL OR :keyword = '' OR p.title LIKE %:keyword%)")
    Page<Performance> findActivePerformances(@Param("category") String category,
                                             @Param("keyword") String keyword,
                                             Pageable pageable);

    List<Performance> findTop10ByPrfStateOrderByCreatedAtDesc(String prfState);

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