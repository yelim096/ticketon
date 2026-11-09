package kr.co.ticketon.seat.hold;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.seat.captcha.SeatCaptchaService;
import kr.co.ticketon.seat.captcha.SeatRateLimiter;
import kr.co.ticketon.seat.dto.MySeatHoldResponseDto;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import kr.co.ticketon.global.security.MemberPrincipal;
import kr.co.ticketon.seat.dto.SeatHoldRequestDto;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/seats/hold")
public class SeatHoldController {

    private final SeatHoldService seatHoldService;
    private final SeatCaptchaService seatCaptchaService;
    private final SeatRateLimiter rateLimiter;

    private static final int HOLD_LIMIT_PER_MINUTE = 20;

    public SeatHoldController(SeatHoldService seatHoldService,
                              SeatCaptchaService seatCaptchaService,
                              SeatRateLimiter rateLimiter) {
        this.seatHoldService = seatHoldService;
        this.seatCaptchaService = seatCaptchaService;
        this.rateLimiter = rateLimiter;
    }

    /**
     * 선택한 좌석들을 일괄 임시 선점한다.
     */
    @PostMapping
    public ResponseEntity<Map<String, Object>> holdSeats(
            @AuthenticationPrincipal MemberPrincipal principal,
            @RequestBody SeatHoldRequestDto request
    ) {
        if (!seatCaptchaService.touchIfActive(principal.getMemberId())) {
            throw new BusinessException(ErrorCode.SEAT_CAPTCHA_REQUIRED);
        }

        // 분당 선점 요청이 한도를 넘으면 인증을 풀어 보안문자를 다시 받게 한다.
        String holdKey = "seat-hold:" + principal.getMemberId();
        if (!rateLimiter.tryAcquire(holdKey, HOLD_LIMIT_PER_MINUTE)) {
            seatCaptchaService.invalidate(principal.getMemberId());
            rateLimiter.reset(holdKey);
            throw new BusinessException(ErrorCode.SEAT_CAPTCHA_REQUIRED);
        }

        LocalDateTime expiresAt = seatHoldService.holdSeats(
                request.getScheduleSeatIds(),
                principal.getMemberId()
        );

        return ResponseEntity.status(HttpStatus.OK).body(
                Map.of(
                        "message", "좌석 임시 선점이 완료되었습니다.",
                        "scheduleSeatIds", request.getScheduleSeatIds(),
                        "holdExpiresAt", expiresAt.toString()
                )
        );
    }

    /**
     * 본인이 선점한 좌석들을 일괄 해제한다.
     */
    @DeleteMapping
    public ResponseEntity<Map<String, Object>> releaseHolds(
            @AuthenticationPrincipal MemberPrincipal principal,
            @RequestBody SeatHoldRequestDto request
    ) {
        List<Long> scheduleSeatIds = request.getScheduleSeatIds();

        seatHoldService.releaseHolds(
                scheduleSeatIds,
                principal.getMemberId()
        );

        return ResponseEntity.ok(
                Map.of(
                        "message", "좌석 임시 선점이 해제되었습니다.",
                        "scheduleSeatIds", scheduleSeatIds
                )
        );
    }

    @GetMapping("/me")
    public List<MySeatHoldResponseDto> getMyActiveHolds(
            @AuthenticationPrincipal MemberPrincipal principal
    ) {
        return seatHoldService.getMyActiveHolds(
                principal.getMemberId()
        );
    }
}
