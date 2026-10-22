package kr.co.ticketon.seat.hold;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import kr.co.ticketon.seat.dto.MySeatHoldResponseDto;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import kr.co.ticketon.global.security.MemberPrincipal;
import kr.co.ticketon.seat.dto.SeatHoldRequestDto;

@RestController
@RequestMapping("/api/seats/hold")
public class SeatHoldController {

    private final SeatHoldService seatHoldService;

    public SeatHoldController(SeatHoldService seatHoldService) {
        this.seatHoldService = seatHoldService;
    }

    /**
     * 선택한 좌석들을 일괄 임시 선점한다.
     */
    @PostMapping
    public ResponseEntity<Map<String, Object>> holdSeats(
            @AuthenticationPrincipal MemberPrincipal principal,
            @RequestBody SeatHoldRequestDto request
    ) {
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
