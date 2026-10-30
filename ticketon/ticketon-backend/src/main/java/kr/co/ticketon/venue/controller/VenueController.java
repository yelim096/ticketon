package kr.co.ticketon.venue.controller;

import kr.co.ticketon.performance.service.PerformanceService;
import kr.co.ticketon.venue.dto.VenueResponseDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/venues")
@RequiredArgsConstructor
public class VenueController {

    private final PerformanceService performanceService;

    // 공연장 상세 조회
    @GetMapping("/{id}")
    public ResponseEntity<VenueResponseDto> getVenueDetail(
            @PathVariable String id
    ) {
        long startedAt = System.nanoTime();

        log.info(
                "[VENUE-CONTROLLER] 공연장 조회 시작 | id={}",
                id
        );

        try {
            VenueResponseDto result =
                    performanceService.getVenueDetail(id);

            log.info(
                    "[VENUE-CONTROLLER] 공연장 조회 완료 | id={}, elapsedMs={}",
                    id,
                    elapsedMs(startedAt)
            );

            return ResponseEntity.ok(result);

        } catch (Exception e) {
            log.error(
                    "[VENUE-CONTROLLER] 공연장 조회 실패 | id={}, elapsedMs={}",
                    id,
                    elapsedMs(startedAt),
                    e
            );

            throw e;
        }
    }

    private long elapsedMs(long startedAt) {
        return (System.nanoTime() - startedAt) / 1_000_000;
    }
}