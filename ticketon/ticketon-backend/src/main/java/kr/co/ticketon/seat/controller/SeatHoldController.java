/*
package kr.co.ticketon.seat.controller;

import kr.co.ticketon.member.entity.Member;
import kr.co.ticketon.member.repository.MemberRepository;
import kr.co.ticketon.seat.dto.SeatHoldRequestDto;
import kr.co.ticketon.seat.hold.SeatHoldService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/schedule-seats")
public class SeatHoldController {

    private final SeatHoldService seatHoldService;
    private final MemberRepository memberRepository;

    public SeatHoldController(
            SeatHoldService seatHoldService,
            MemberRepository memberRepository
    ) {
        this.seatHoldService = seatHoldService;
        this.memberRepository = memberRepository;
    }

    // 좌석 임시 선점
    @PostMapping("/{scheduleSeatId}/hold")
    public ResponseEntity<String> holdSeat(
            @PathVariable Long scheduleSeatId,
            @RequestBody SeatHoldRequestDto request
    ) {
        try {
            Member member = memberRepository
                    .findById(request.getMemberId())
                    .orElseThrow(() ->
                            new IllegalArgumentException(
                                    "존재하지 않는 회원입니다."
                            )
                    );

            seatHoldService.holdSeat(scheduleSeatId, member);

            return ResponseEntity.ok("좌석을 임시 선점했습니다.");

        } catch (IllegalArgumentException e) {
            return ResponseEntity
                    .status(HttpStatus.NOT_FOUND)
                    .body(e.getMessage());

        } catch (IllegalStateException e) {
            return ResponseEntity
                    .status(HttpStatus.CONFLICT)
                    .body(e.getMessage());
        }
    }
}
*/


package kr.co.ticketon.seat.controller;

import kr.co.ticketon.seat.dto.SeatHoldRequestDto;

import kr.co.ticketon.seat.hold.SeatHoldService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/seats")
public class SeatHoldController {

    private final SeatHoldService seatHoldService;

    public SeatHoldController(SeatHoldService seatHoldService) {
        this.seatHoldService = seatHoldService;
    }

    @PostMapping("/{scheduleSeatId}/hold")
    public ResponseEntity<Map<String, String>> holdSeat(
            @PathVariable Long scheduleSeatId,
            @RequestBody SeatHoldRequestDto request
    ) {
        seatHoldService.holdSeat(
                scheduleSeatId,
                request.getMemberId()
        );

        return ResponseEntity.ok(
                Map.of("message", "좌석 임시 선점에 성공했습니다.")
        );
    }

    @DeleteMapping("/{scheduleSeatId}/hold")
    public ResponseEntity<Map<String, String>> releaseHold(
            @PathVariable Long scheduleSeatId,
            @RequestBody SeatHoldRequestDto request
    ) {
        seatHoldService.releaseHold(
                scheduleSeatId,
                request.getMemberId()
        );

        return ResponseEntity.ok(
                Map.of("message", "좌석 임시 선점을 해제했습니다.")
        );
    }
}