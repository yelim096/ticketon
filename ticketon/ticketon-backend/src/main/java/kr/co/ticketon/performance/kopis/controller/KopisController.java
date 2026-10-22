package kr.co.ticketon.performance.kopis.controller;

import kr.co.ticketon.performance.kopis.KopisApiService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/kopis")
@RequiredArgsConstructor
public class KopisController {

    private final KopisApiService kopisApiService;

    @GetMapping("/sync")
    public ResponseEntity<String> syncData(
            @RequestParam(defaultValue = "20260101") String stdate,
            @RequestParam(defaultValue = "20261231") String eddate
    ) {
        kopisApiService.fetchAndSavePerformances(stdate, eddate, 1, 50);
        return ResponseEntity.ok("KOPIS 실제 공연 데이터 적재 완료!");
    }
}