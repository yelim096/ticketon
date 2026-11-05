
package kr.co.ticketon.admin.service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;

import kr.co.ticketon.admin.dto.request.EventRequest;
import kr.co.ticketon.admin.dto.response.EventResponse;
import kr.co.ticketon.event.entity.Event;
import kr.co.ticketon.event.repository.EventRepository;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminEventService {

    private static final ZoneId SEOUL_ZONE = ZoneId.of("Asia/Seoul");

    private final EventRepository eventRepository;
    private final EventImageService eventImageService;

    /**
     * 이벤트 등록
     */
    @Transactional
    public EventResponse createEvent(EventRequest request) {
        validatePeriod(request);

        LocalDateTime now = LocalDateTime.now(SEOUL_ZONE);

        String status = calculateStatus(
                request.startAt(),
                request.endAt(),
                now
        );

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

        // 수정 전 기존 이미지 URL 보관
        String oldImageUrl = event.getImageUrl();

        LocalDateTime now = LocalDateTime.now(SEOUL_ZONE);

        String status = calculateStatus(
                request.startAt(),
                request.endAt(),
                now
        );

        // 이벤트 정보 수정
        event.update(
                request.title(),
                request.description(),
                request.imageUrl(),
                request.startAt(),
                request.endAt(),
                status
        );

        // 이미지 URL이 변경된 경우에만 기존 이미지 삭제 예약
        if (!Objects.equals(oldImageUrl, request.imageUrl())
                && eventImageService.isInternalEventImage(oldImageUrl)) {

            // DB 트랜잭션이 정상적으로 커밋된 후 기존 파일 삭제
            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            eventImageService.deleteIfUnused(oldImageUrl);
                        }
                    }
            );
        }

        return EventResponse.from(event);
    }

    /**
     * 운영 기간에 따른 이벤트 상태 계산
     */
    private String calculateStatus(
            LocalDateTime startAt,
            LocalDateTime endAt,
            LocalDateTime now
    ) {
        if (now.isBefore(startAt)) {
            return "UPCOMING";
        }

        if (now.isAfter(endAt)) {
            return "ENDED";
        }

        return "ONGOING";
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
                        new BusinessException(ErrorCode.NOT_FOUND)
                );
    }

    /**
     * 이벤트 기간 검증
     */
    private void validatePeriod(EventRequest request) {
        if (request == null
                || request.startAt() == null
                || request.endAt() == null
                || !request.startAt().isBefore(request.endAt())) {

            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
    }
}
