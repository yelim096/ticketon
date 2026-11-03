package kr.co.ticketon.notification.controller;

import java.util.List;
import java.util.Map;

import org.springframework.data.web.PagedModel;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import kr.co.ticketon.global.response.ApiResponse;
import kr.co.ticketon.global.security.MemberPrincipal;
import kr.co.ticketon.notification.dto.NotificationResponse;
import kr.co.ticketon.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;

/*
 * 회원 알림함. /api/** 라서 SecurityConfig 에서 로그인한 회원만 들어온다 (따로 설정 추가 없음)
 * 회원 ID 는 요청에서 받지 않고 로그인 정보(쿠키 토큰)에서 꺼낸다 → 남의 알림을 볼 수 없다
 */
@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping
    public ApiResponse<PagedModel<NotificationResponse>> getMyNotifications(
            @AuthenticationPrincipal MemberPrincipal principal,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(50) int size) {
        return ApiResponse.ok(new PagedModel<>(
                notificationService.getMyNotifications(principal.getMemberId(), page, size)));
    }

    /* 안 읽은 알림 수 → { "count": 3 } */
    @GetMapping("/unread-count")
    public ApiResponse<Map<String, Long>> countUnread(@AuthenticationPrincipal MemberPrincipal principal) {
        return ApiResponse.ok(Map.of("count", notificationService.countUnread(principal.getMemberId())));
    }

    /* 한 건 읽음 */
    @PatchMapping("/{id}/read")
    public ApiResponse<Void> markRead(@AuthenticationPrincipal MemberPrincipal principal, @PathVariable Long id) {
        notificationService.markRead(principal.getMemberId(), id);
        return ApiResponse.ok();
    }

    /* 모두 읽음 → { "updated": 5 } */
    @PatchMapping("/read-all")
    public ApiResponse<Map<String, Integer>> markAllRead(@AuthenticationPrincipal MemberPrincipal principal) {
        return ApiResponse.ok(Map.of("updated", notificationService.markAllRead(principal.getMemberId())));
    }

    /* 왼쪽 아래 팝업: 선호 장르 공연 알림을 만든 뒤 안 읽은 최신 4건 */
    @GetMapping("/genre-openings")
    public ApiResponse<List<NotificationResponse>> getGenreOpenings(
            @AuthenticationPrincipal MemberPrincipal principal) {
        return ApiResponse.ok(notificationService.getGenreOpenings(principal.getMemberId()));
    }

    /* 팝업 "모두 닫기" → { "updated": 2 }  (한 건 닫기는 위의 PATCH /{id}/read 를 그대로 사용) */
    @PatchMapping("/genre-openings/read-all")
    public ApiResponse<Map<String, Integer>> closeGenreOpenings(
            @AuthenticationPrincipal MemberPrincipal principal) {
        return ApiResponse.ok(Map.of("updated", notificationService.closeGenreOpenings(principal.getMemberId())));
    }
}