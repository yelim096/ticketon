package kr.co.ticketon.admin.controller;

import java.util.List;

import kr.co.ticketon.admin.service.AdminTicketCheckService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import kr.co.ticketon.admin.dto.AdminTicketCheckResponse;
import kr.co.ticketon.admin.dto.AdminTodayEntryResponse;
import kr.co.ticketon.global.response.ApiResponse;
import lombok.RequiredArgsConstructor;

/*
 * 관리자 검표(입장 확인). /api/admin/** 라서 SecurityConfig 에서 이미 ADMIN 만 통과한다.
 */
@RestController
@RequestMapping("/api/admin/tickets")
@RequiredArgsConstructor
public class AdminTicketController {

    private final AdminTicketCheckService adminTicketCheckService;

    /*
     * 티켓 조회 (입장 처리 X). 예) GET /api/admin/tickets/check?code=3f9a...  (QR 값 또는 티켓 번호)
     * QR 값이 URL 에 들어가지만 관리자만 부르는 API 이고, 어차피 화면에 찍히는 값이라 GET 으로 둔다
     */
    @GetMapping("/check")
    public ApiResponse<AdminTicketCheckResponse> check(@RequestParam String code) {
        return ApiResponse.ok(adminTicketCheckService.check(code));
    }

    /* 입장 처리. 예) POST /api/admin/tickets/12/check-in → 처리 후 티켓 정보(USED) */
    @PostMapping("/{ticketId}/check-in")
    public ApiResponse<AdminTicketCheckResponse> checkIn(@PathVariable Long ticketId) {
        return ApiResponse.ok(adminTicketCheckService.checkIn(ticketId));
    }

    /* 회차별 티켓 명단 (입장·미입장). 예) GET /api/admin/tickets/schedules/41 */
    @GetMapping("/schedules/{scheduleId}")
    public ApiResponse<List<AdminTicketCheckResponse>> scheduleTickets(@PathVariable Long scheduleId) {
        return ApiResponse.ok(adminTicketCheckService.scheduleTickets(scheduleId));
    }

    /* 오늘 회차별 입장 현황. 예) GET /api/admin/tickets/today */
    @GetMapping("/today")
    public ApiResponse<List<AdminTodayEntryResponse>> today() {
        return ApiResponse.ok(adminTicketCheckService.todayEntries());
    }
}