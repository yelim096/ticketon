
package kr.co.ticketon.event.dto.response;

import java.time.LocalDateTime;

import kr.co.ticketon.event.entity.Event;

public record MemberEventResponse(
        Long eventId,
        String title,
        String description,
        String imageUrl,
        LocalDateTime startAt,
        LocalDateTime endAt,
        String status,
        EventCouponResponse coupon
) {

    public static MemberEventResponse from(
            Event event,
            EventCouponResponse coupon
    ) {
        return new MemberEventResponse(
                event.getEventId(),
                event.getTitle(),
                event.getDescription(),
                event.getImageUrl(),
                event.getStartAt(),
                event.getEndAt(),
                event.getStatus(),
                coupon
        );
    }
}
