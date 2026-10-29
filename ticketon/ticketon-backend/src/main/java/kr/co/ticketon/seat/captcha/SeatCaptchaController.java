package kr.co.ticketon.seat.captcha;

import java.util.Map;

import kr.co.ticketon.global.security.MemberPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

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

    private final SeatCaptchaService seatCaptchaService;

    @GetMapping
    public ApiResponse<Map<String, Object>> issue() {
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
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "보안문자가 일치하지 않습니다. 다시 입력해 주세요.");
        }
        if (result == SeatCaptchaService.VerifyResult.EXPIRED) {
            throw new ResponseStatusException(HttpStatus.GONE,
                    "보안문자가 만료되었거나 오답 횟수를 초과했습니다.");
        }

        seatCaptchaService.markVerified(principal.getMemberId());
        return ApiResponse.ok(Map.of("verified", true));
    }
}
