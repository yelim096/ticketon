
package kr.co.ticketon.admin.controller;

import java.util.List;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import kr.co.ticketon.admin.dto.request.EventRequest;
import kr.co.ticketon.admin.dto.response.EventResponse;
import kr.co.ticketon.admin.service.AdminEventService;
import kr.co.ticketon.global.response.ApiResponse;

@RestController
@RequestMapping("/api/admin/events")
@RequiredArgsConstructor
public class AdminEventController {

    private final AdminEventService adminEventService;

    /**
     * 이벤트 등록
     */
    @PostMapping
    public ResponseEntity<ApiResponse<EventResponse>> createEvent(
            @Valid @RequestBody EventRequest request
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(adminEventService.createEvent(request))
        );
    }

    /**
     * 이벤트 전체 목록 조회
     */
    @GetMapping
    public ResponseEntity<ApiResponse<List<EventResponse>>> getEvents() {
        return ResponseEntity.ok(
                ApiResponse.ok(adminEventService.getEvents())
        );
    }

    /**
     * 이벤트 상세 조회
     */
    @GetMapping("/{eventId}")
    public ResponseEntity<ApiResponse<EventResponse>> getEvent(
            @PathVariable Long eventId
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(adminEventService.getEvent(eventId))
        );
    }

    /**
     * 이벤트 수정
     */
    @PutMapping("/{eventId}")
    public ResponseEntity<ApiResponse<EventResponse>> updateEvent(
            @PathVariable Long eventId,
            @Valid @RequestBody EventRequest request
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(
                        adminEventService.updateEvent(eventId, request)
                )
        );
    }
}
