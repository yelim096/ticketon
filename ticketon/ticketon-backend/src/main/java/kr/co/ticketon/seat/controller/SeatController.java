package kr.co.ticketon.seat.controller;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.global.security.MemberPrincipal;
import kr.co.ticketon.seat.captcha.SeatCaptchaService;
import kr.co.ticketon.seat.captcha.SeatRateLimiter;
import kr.co.ticketon.seat.dto.SeatResponseDto;
import kr.co.ticketon.seat.entity.ScheduleSeatStatus;
import kr.co.ticketon.seat.service.SeatService;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/schedules/{scheduleId}/seats")
public class SeatController {

    private static final int SEAT_MAP_LIMIT_PER_MINUTE = 120;

    private final SeatService seatService;
    private final SeatCaptchaService seatCaptchaService;
    private final SeatRateLimiter rateLimiter;

    public SeatController(SeatService seatService,
                          SeatCaptchaService seatCaptchaService,
                          SeatRateLimiter rateLimiter) {
        this.seatService = seatService;
        this.seatCaptchaService = seatCaptchaService;
        this.rateLimiter = rateLimiter;
    }

    /**
     * 특정 공연 회차의 전체 좌석 조회
     */
    @GetMapping
    public List<SeatResponseDto> getSeatsBySchedule(
            @PathVariable Long scheduleId,
            @AuthenticationPrincipal MemberPrincipal principal
    ) {
        // 분당 조회가 한도를 넘으면 인증을 풀어 보안문자를 다시 받게 한다.
        if (principal != null && principal.getMemberId() != null) {
            String key = "seat-map:" + principal.getMemberId();
            if (!rateLimiter.tryAcquire(key, SEAT_MAP_LIMIT_PER_MINUTE)) {
                seatCaptchaService.invalidate(principal.getMemberId());
                rateLimiter.reset(key);
                throw new BusinessException(ErrorCode.SEAT_CAPTCHA_REQUIRED);
            }
        }

        return seatService.getSeatsBySchedule(scheduleId);
    }

    /**
     * 특정 공연 회차의 좌석을 상태별로 조회
     */
    @GetMapping("/status")
    public List<SeatResponseDto> getSeatsByScheduleAndStatus(
            @PathVariable Long scheduleId,
            @RequestParam ScheduleSeatStatus status
    ) {
        return seatService.getSeatsByScheduleAndStatus(scheduleId, status);
    }
}
