package kr.co.ticketon.payment.controller;

import jakarta.validation.Valid;
import kr.co.ticketon.global.response.ApiResponse;
import kr.co.ticketon.global.security.MemberPrincipal;
import kr.co.ticketon.payment.dto.*;
import kr.co.ticketon.payment.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    /** 결제 화면 요약: 공연·일시·좌석·금액. {paymentId} 매핑보다 먼저 선언해 "summary" 가 id 로 해석되지 않게 한다. */
    @GetMapping("/summary")
    public ApiResponse<PaymentSummaryResponse> summary(@AuthenticationPrincipal MemberPrincipal principal,
                                                       @RequestParam Long bookingId) {
        return ApiResponse.ok(paymentService.getSummary(principal.getMemberId(), bookingId));
    }

    /** 결제 준비: 로그인한 회원의 예매 기준으로 서버가 금액을 계산해 결제 건을 만든다. */
    @PostMapping
    public ApiResponse<PaymentResponse> create(@AuthenticationPrincipal MemberPrincipal principal,
                                               @Valid @RequestBody PaymentCreateRequest req) {
        return ApiResponse.ok(paymentService.create(principal.getMemberId(), req));
    }

    /** 결제 승인: 포트원 결제를 서버에서 검증한 뒤 예매 확정·티켓 발급 */
    @PostMapping("/{paymentId}/confirm")
    public ApiResponse<PaymentResponse> confirm(@AuthenticationPrincipal MemberPrincipal principal,
                                                @PathVariable Long paymentId,
                                                @Valid @RequestBody PaymentConfirmRequest req) {
        System.out.println("principal: "+ principal.getMemberId());
        System.out.println("paymentId: "+ paymentId);
        System.out.println("req : " + req);
        ApiResponse<PaymentResponse> res = ApiResponse.ok(paymentService.confirm(principal.getMemberId(), paymentId, req));
        System.out.println("res: " +  res);
        return res;
    }

    @GetMapping("/{paymentId}")
    public ApiResponse<PaymentResponse> get(@AuthenticationPrincipal MemberPrincipal principal,
                                            @PathVariable Long paymentId) {
        return ApiResponse.ok(paymentService.get(principal.getMemberId(), paymentId));
    }

}
