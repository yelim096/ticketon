package kr.co.ticketon.performance.kopis.controller;

import kr.co.ticketon.performance.kopis.service.KopisApiService;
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

    /**
     * KOPIS 공연 데이터 수동 동기화 API
     * 예시 URL:
     * 1) 공연중 150개 적재: /api/kopis/sync?state=02&count=150
     * 2) 공연예정 50개 적재: /api/kopis/sync?state=01&count=50
     */
    @GetMapping("/sync")
    public ResponseEntity<String> syncData(
            @RequestParam(defaultValue = "02") String state,   // 기본값: 공연중("02")
            @RequestParam(defaultValue = "150") int count      // 기본값: 150개
    ) {
        // 공용 DB에 영향 없이 기존 데이터를 보존하며 신규 데이터만 지정한 개수만큼 채움
        kopisApiService.fetchAndSaveByStateOnly(state, count);

        String stateName = "02".equals(state) ? "공연중" : ("01".equals(state) ? "공연예정" : "기타");
        return ResponseEntity.ok(String.format("KOPIS [%s] 데이터 신규 %d개 적재 완료!", stateName, count));
    }
}