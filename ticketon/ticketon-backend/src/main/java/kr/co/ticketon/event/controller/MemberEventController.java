package kr.co.ticketon.event.controller;

import java.util.List;

import kr.co.ticketon.event.dto.response.MemberEventResponse;
import kr.co.ticketon.event.service.MemberEventService;
import kr.co.ticketon.global.response.ApiResponse;
import kr.co.ticketon.global.security.MemberPrincipal;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/events")
public class MemberEventController {

    private final MemberEventService memberEventService;

    /**
     * 회원 이벤트 목록 조회
     */
    @GetMapping
    public ResponseEntity<ApiResponse<List<MemberEventResponse>>> getEvents(
            @AuthenticationPrincipal MemberPrincipal principal
    ) {

        Long memberId = principal == null
                ? null
                : principal.getMemberId();

        List<MemberEventResponse> events =
                memberEventService.getEvents(memberId);

        return ResponseEntity.ok(
                ApiResponse.ok(events)
        );
    }

    /**
     * 회원 이벤트 상세 조회
     */
    @GetMapping("/{eventId}")
    public ResponseEntity<ApiResponse<MemberEventResponse>> getEvent(
            @PathVariable Long eventId,
            @AuthenticationPrincipal MemberPrincipal principal
    ) {

        Long memberId = principal == null
                ? null
                : principal.getMemberId();

        MemberEventResponse event =
                memberEventService.getEvent(eventId, memberId);

        return ResponseEntity.ok(
                ApiResponse.ok(event)
        );
    }
}