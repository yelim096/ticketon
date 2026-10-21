package kr.co.ticketon.performance.repository;

import kr.co.ticketon.performance.entity.PerformanceImage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PerformanceImageRepository extends JpaRepository<PerformanceImage, Long> {
    List<PerformanceImage> findByPerformanceId(String performanceId);
}