package kr.co.ticketon.ticket.controller;

import java.util.List;
import kr.co.ticketon.global.response.ApiResponse;
import kr.co.ticketon.global.security.MemberPrincipal;
import kr.co.ticketon.ticket.dto.TicketResponse;
import kr.co.ticketon.ticket.service.TicketService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/tickets")
@RequiredArgsConstructor
public class TicketController {

    private final TicketService ticketService;

    @GetMapping
    public ApiResponse<List<TicketResponse>> myTickets(@AuthenticationPrincipal MemberPrincipal principal) {
        return ApiResponse.ok(ticketService.findMyTickets(principal.getMemberId()));
    }

    @GetMapping("/{ticketId}")
    public ApiResponse<TicketResponse> detail(@AuthenticationPrincipal MemberPrincipal principal,
                                              @PathVariable Long ticketId) {
        return ApiResponse.ok(ticketService.findOne(ticketId, principal.getMemberId()));
    }

}
