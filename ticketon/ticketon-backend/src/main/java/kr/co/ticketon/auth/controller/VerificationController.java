package kr.co.ticketon.auth.controller;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import kr.co.ticketon.auth.dto.VerificationDto;
import kr.co.ticketon.auth.service.VerificationService;
import kr.co.ticketon.global.response.ApiResponse;
import lombok.RequiredArgsConstructor;

/**
 * 이메일·문자 인증번호 API (로그인 불필요)
 */
@RestController
@RequestMapping("/api/auth/verifications")
@RequiredArgsConstructor
public class VerificationController {

    private final VerificationService verificationService;

    /** 인증번호 확인. 요청: { verificationType, verificationTarget, verificationCode } */
    @PostMapping("/confirm")
    public ApiResponse<VerificationDto> confirm(
            @Validated(VerificationDto.Confirm.class) @RequestBody VerificationDto request) {
        return ApiResponse.ok(verificationService.confirm(request));
    }

    /**
     * 인증번호 발송·재전송. 요청: { verificationType, verificationTarget }
     * purpose: signup | password-reset | phone-change
     * 예) POST /api/auth/verifications/signup  { "verificationType": "EMAIL", "verificationTarget": "user@test.com" }
     */
    @PostMapping("/{purpose}")
    public ApiResponse<VerificationDto> send(
            @PathVariable String purpose,
            @Validated(VerificationDto.Send.class) @RequestBody VerificationDto request) {
        return ApiResponse.ok(verificationService.send(VerificationService.Purpose.fromPath(purpose), request));
    }
}
