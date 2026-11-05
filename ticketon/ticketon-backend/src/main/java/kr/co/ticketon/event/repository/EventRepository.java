package kr.co.ticketon.event.repository;

import java.util.List;
import kr.co.ticketon.event.entity.Event;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventRepository extends JpaRepository<Event, Long> {

    List<Event> findAllByStatusOrderByStartAtAsc(String status);

    List<Event> findAllByOrderByStartAtAsc();

    // 해당 이미지 경로를 사용하는 이벤트가 있는지 확인
    boolean existsByImageUrl(String imageUrl);
}