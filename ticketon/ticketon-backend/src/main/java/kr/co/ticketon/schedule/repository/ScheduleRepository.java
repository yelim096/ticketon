package kr.co.ticketon.schedule.repository;

import kr.co.ticketon.schedule.entity.PerformanceSchedule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface ScheduleRepository extends JpaRepository<PerformanceSchedule, Long> {

    // ✅ performanceId 타입을 Long에서 String으로 변경
    List<PerformanceSchedule> findByPerformance_PerformanceIdAndStartAtBetween(
            String performanceId, LocalDateTime startAt, LocalDateTime endAt);
}