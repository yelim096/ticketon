
package kr.co.ticketon.event.service;

import java.time.LocalDateTime;
import java.time.ZoneId;

import kr.co.ticketon.event.entity.Event;
import kr.co.ticketon.event.repository.EventRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class EventStatusScheduler {

    private static final ZoneId SEOUL_ZONE = ZoneId.of("Asia/Seoul");

    private final EventRepository eventRepository;

    /**
     * 매분 이벤트 운영 기간을 확인하고 상태 자동 갱신
     */
    @Scheduled(cron = "0 * * * * *", zone = "Asia/Seoul")
    @Transactional
    public void updateEventStatuses() {

        LocalDateTime now = LocalDateTime.now(SEOUL_ZONE);

        for (Event event : eventRepository.findAll()) {

            String newStatus;

            if (now.isBefore(event.getStartAt())) {
                newStatus = "UPCOMING";
            } else if (now.isAfter(event.getEndAt())) {
                newStatus = "ENDED";
            } else {
                newStatus = "ONGOING";
            }

            event.updateStatus(newStatus);
        }
    }
}
