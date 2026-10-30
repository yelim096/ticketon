package kr.co.ticketon.member.controller;

import java.util.List;

import kr.co.ticketon.member.dto.MyBookingSummary;
import kr.co.ticketon.member.service.MyBookingQueryService;
import kr.co.ticketon.member.dto.MyBookingSeat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import kr.co.ticketon.global.response.ApiResponse;
import kr.co.ticketon.global.security.MemberPrincipal;
import lombok.RequiredArgsConstructor;

/**
 * 마이페이지 예매 요약 API (로그인 필요, 읽기 전용)
 * GET /api/members/me/bookings          → 내 예매 목록 (공연명·공연일시·공연장·좌석 수 포함, 최근순)
 * GET /api/members/me/bookings/{id}     → 내 예매 한 건 요약 (예매 상세 화면 제목·공연 정보)
 * GET /api/members/me/bookings/{id}/seats → 좌석 위치(A구역 F열 5번)·권종 + 발급된 티켓 번호
 * 취소는 기존 POST /api/bookings/{id}/cancel 을 그대로 쓴다.
 */
@RestController
@RequestMapping("/api/members/me/bookings")
@RequiredArgsConstructor
public class MyBookingController {

    private final MyBookingQueryService myBookingQueryService;

    @GetMapping
    public ApiResponse<List<MyBookingSummary>> getMyBookings(@AuthenticationPrincipal MemberPrincipal principal) {
        return ApiResponse.ok(myBookingQueryService.getMyBookings(principal.getMemberId()));
    }

    @GetMapping("/{bookingId}")
    public ApiResponse<MyBookingSummary> getMyBooking(@AuthenticationPrincipal MemberPrincipal principal,
                                                      @PathVariable Long bookingId) {
        return ApiResponse.ok(myBookingQueryService.getMyBooking(principal.getMemberId(), bookingId));
    }

    @GetMapping("/{bookingId}/seats")
    public ApiResponse<List<MyBookingSeat>> getMyBookingSeats(@AuthenticationPrincipal MemberPrincipal principal,
                                                              @PathVariable Long bookingId) {
        return ApiResponse.ok(myBookingQueryService.getMyBookingSeats(principal.getMemberId(), bookingId));
    }
}
