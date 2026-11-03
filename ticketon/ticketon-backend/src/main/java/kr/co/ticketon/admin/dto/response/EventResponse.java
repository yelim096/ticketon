package kr.co.ticketon.admin.dto.response;

import java.time.LocalDateTime;
import kr.co.ticketon.event.entity.Event;

public record EventResponse(
        Long eventId,
        String title,
        String description,
        String imageUrl,
        LocalDateTime startAt,
        LocalDateTime endAt,
        String status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {

    public static EventResponse from(Event event) {
        return new EventResponse(
                event.getEventId(),
                event.getTitle(),
                event.getDescription(),
                event.getImageUrl(),
                event.getStartAt(),
                event.getEndAt(),
                event.getStatus(),
                event.getCreatedAt(),
                event.getUpdatedAt()
        );
    }
}