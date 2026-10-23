
package kr.co.ticketon.performance.kopis.controller;

import kr.co.ticketon.performance.kopis.service.KopisApiService;
import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/kopis")
@RequiredArgsConstructor
public class KopisAdminController {

    private final KopisApiService kopisApiService;

    /**
     * 예술의전당 공연 전용 수집 API
     */
    @GetMapping("/arts-center/sync")
    public ResponseEntity<Map<String, Object>> syncArtsCenter() {
        int savedCount =
                kopisApiService.fetchAndSaveArtsCenterPerformances();

        return ResponseEntity.ok(Map.of(
                "success", true,
                "message", "예술의전당 공연 수집 완료",
                "savedCount", savedCount
        ));
    }
}
