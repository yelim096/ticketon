package kr.co.ticketon.performance.kopis.service;

import kr.co.ticketon.performance.entity.Performance;
import kr.co.ticketon.performance.repository.PerformanceRepository;
import kr.co.ticketon.venue.repository.VenueRepository;
import kr.co.ticketon.schedule.entity.PerformanceSchedule;
import kr.co.ticketon.schedule.repository.ScheduleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class KopisService {

    private final PerformanceRepository performanceRepository;
    private final VenueRepository venueRepository;
    private final ScheduleRepository scheduleRepository;

    private final String SERVICE_KEY = "YOUR_KOPIS_API_KEY";

    @Transactional
    public void fetchAndSavePerformances() {
        // 여기에 KOPIS API 호출 및 파싱 로직을 작성하시고,
        // 공연 객체를 save한 직후 아래 코드를 실행하시면 됩니다.

        Performance savedPerformance = null; // 파싱된 Performance 객체를 save한 결과

        if (savedPerformance != null && savedPerformance.getStartDate() != null) {
            PerformanceSchedule schedule = PerformanceSchedule.builder()
                    .performance(savedPerformance)
                    .venue(savedPerformance.getVenue())
                    .startAt(savedPerformance.getStartDate().atTime(19, 0))
                    .endAt(savedPerformance.getStartDate().atTime(21, 0))
                    .status("SCHEDULED")
                    .build();

            scheduleRepository.save(schedule);
        }
    }
}