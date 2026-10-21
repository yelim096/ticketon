package kr.co.ticketon.performance.repository;

import kr.co.ticketon.performance.entity.Performance;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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
}