package kr.co.ticketon.seat.captcha;

import java.util.Map;

import org.springframework.http.HttpStatus;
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

    @PostMapping("/verify")
    public ApiResponse<Map<String, Boolean>> verify(@Valid @RequestBody VerifyRequest request) {
        boolean verified = seatCaptchaService.verify(request.captchaId(), request.answer());

        if (!verified) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "보안문자가 올바르지 않거나 만료되었습니다.");
        }

        return ApiResponse.ok(Map.of("verified", true));
    }

    public record VerifyRequest(
            @NotBlank String captchaId,
            @NotBlank String answer
    ) {}
}
