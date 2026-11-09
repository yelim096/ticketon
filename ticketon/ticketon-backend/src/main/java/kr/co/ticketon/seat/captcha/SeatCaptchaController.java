package kr.co.ticketon.seat.captcha;

import java.util.Map;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.global.security.MemberPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import kr.co.ticketon.global.response.ApiResponse;
import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.GetMapping;

/**
 * 예매용 CAPTCHA API.
 * GET  /api/seats/captcha
 * POST /api/seats/captcha/verify
 */
@RestController
@RequestMapping("/api/seats/captcha")
@RequiredArgsConstructor
public class SeatCaptchaController {

    private static final int ISSUE_LIMIT_PER_MINUTE = 10;

    private final SeatCaptchaService seatCaptchaService;
    private final SeatRateLimiter rateLimiter;

    @GetMapping
    public ApiResponse<Map<String, Object>> issue(
            @AuthenticationPrincipal MemberPrincipal principal,
            HttpServletRequest httpRequest
    ) {
        // 로그인 회원이면 회원 기준, 아니면 접속 IP 기준으로 센다.
        boolean member = principal != null && principal.getMemberId() != null;
        String who = member ? "m:" + principal.getMemberId() : "ip:" + httpRequest.getRemoteAddr();

        // 분당 발급 한도를 넘으면 인증을 풀고 요청을 거절한다. (오래된 요청이 1분 지나면 다시 발급된다)
        if (!rateLimiter.tryAcquire("captcha-issue:" + who, ISSUE_LIMIT_PER_MINUTE)) {
            if (member) {
                seatCaptchaService.invalidate(principal.getMemberId());
            }
            throw new BusinessException(ErrorCode.SEAT_REQUEST_LIMIT);
        }
        return ApiResponse.ok(seatCaptchaService.issue());
    }

    public record VerifyRequest(
            @NotBlank String captchaId,
            @NotBlank String answer
    ) {}

    @GetMapping("/status")
    public ApiResponse<Map<String, Boolean>> status(
            @AuthenticationPrincipal MemberPrincipal principal
    ) {
        return ApiResponse.ok(Map.of(
                "verified",
                seatCaptchaService.touchIfActive(principal.getMemberId())
        ));
    }

    @PostMapping("/verify")
    public ApiResponse<Map<String, Boolean>> verify(
            @AuthenticationPrincipal MemberPrincipal principal,
            @Valid @RequestBody VerifyRequest request
    ) {
        SeatCaptchaService.VerifyResult result =
                seatCaptchaService.verify(request.captchaId(), request.answer());

        if (result == SeatCaptchaService.VerifyResult.WRONG) {
            throw new BusinessException(ErrorCode.CAPTCHA_INVALID);
        }
        if (result == SeatCaptchaService.VerifyResult.EXPIRED) {
            throw new BusinessException(ErrorCode.SEAT_CAPTCHA_EXPIRED);
        }

        seatCaptchaService.markVerified(principal.getMemberId());
        return ApiResponse.ok(Map.of("verified", true));
    }
}
