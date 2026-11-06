package kr.co.ticketon.ticket.controller;

import java.util.List;
import jakarta.validation.Valid;
import kr.co.ticketon.global.response.ApiResponse;
import kr.co.ticketon.global.security.MemberPrincipal;
import kr.co.ticketon.ticket.dto.TicketResponse;
import kr.co.ticketon.ticket.dto.TicketQrScanRequest;
import kr.co.ticketon.ticket.service.TicketService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/api/tickets")
@RequiredArgsConstructor
public class TicketController {

    private final TicketService ticketService;

    @GetMapping
    public ApiResponse<List<TicketResponse>> myTickets(@AuthenticationPrincipal MemberPrincipal principal,
                                                       @RequestParam(required = false) Long bookingId) {
        return ApiResponse.ok(ticketService.findMyTickets(principal.getMemberId(), bookingId));
    }

    @GetMapping("/{ticketId}")
    public ApiResponse<TicketResponse> detail(@AuthenticationPrincipal MemberPrincipal principal,
                                              @PathVariable Long ticketId) {
        return ApiResponse.ok(ticketService.findOne(ticketId, principal.getMemberId()));
    }

    /** 현장 입장 QR 검사. 입장 처리는 관리자 권한으로만 가능하다. */
    @PostMapping("/scan")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<TicketResponse> scan(@Valid @RequestBody TicketQrScanRequest request) {
        return ApiResponse.ok(ticketService.verifyAndUseByQr(request.qrToken()));
    }

}
