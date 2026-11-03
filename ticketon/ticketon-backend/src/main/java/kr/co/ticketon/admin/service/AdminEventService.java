package kr.co.ticketon.admin.service;

import java.util.List;
import kr.co.ticketon.admin.dto.request.EventRequest;
import kr.co.ticketon.admin.dto.response.EventResponse;
import kr.co.ticketon.event.entity.Event;
import kr.co.ticketon.event.repository.EventRepository;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminEventService {

    private final EventRepository eventRepository;

    /**
     * 이벤트 등록
     */
    @Transactional
    public EventResponse createEvent(EventRequest request) {

        validatePeriod(request);

        String status = request.status() == null || request.status().isBlank()
                ? "UPCOMING"
                : request.status();

        Event event = new Event(
                request.title(),
                request.description(),
                request.imageUrl(),
                request.startAt(),
                request.endAt(),
                status
        );

        return EventResponse.from(eventRepository.save(event));
    }

    /**
     * 이벤트 전체 목록 조회
     */
    public List<EventResponse> getEvents() {

        return eventRepository.findAllByOrderByStartAtAsc()
                .stream()
                .map(EventResponse::from)
                .toList();
    }

    /**
     * 이벤트 상세 조회
     */
    public EventResponse getEvent(Long eventId) {

        Event event = findEvent(eventId);

        return EventResponse.from(event);
    }

    /**
     * 이벤트 수정
     */
    @Transactional
    public EventResponse updateEvent(Long eventId, EventRequest request) {

        validatePeriod(request);

        Event event = findEvent(eventId);

        event.update(
                request.title(),
                request.description(),
                request.imageUrl(),
                request.startAt(),
                request.endAt(),
                request.status()
        );

        return EventResponse.from(event);
    }

    /**
     * 이벤트 조회
     */
    private Event findEvent(Long eventId) {

        if (eventId == null) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        return eventRepository.findById(eventId)
                .orElseThrow(() ->
                        new BusinessException(ErrorCode.NOT_FOUND));
    }

    /**
     * 이벤트 기간 검증
     */
    private void validatePeriod(EventRequest request) {

        if (request.startAt() == null || request.endAt() == null
                || !request.startAt().isBefore(request.endAt())) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
    }
}