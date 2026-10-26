
package kr.co.ticketon.performance.kopis.controller;

import kr.co.ticketon.performance.kopis.service.KopisApiService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/kopis")
@RequiredArgsConstructor
public class KopisController {

    private final KopisApiService kopisApiService;

    @PostMapping("/sync")
    public ResponseEntity<String> syncData(
            @RequestParam(defaultValue = "02") String state,
            @RequestParam(defaultValue = "150") int count
    ) {
        kopisApiService.fetchAndSaveByStateOnly(state, count);

        String stateName = "02".equals(state)
                ? "공연중"
                : ("01".equals(state) ? "공연예정" : "기타");

        return ResponseEntity.ok(
                String.format(
                        "KOPIS [%s] 데이터 신규 %d개 적재 완료!",
                        stateName,
                        count
                )
        );
    }
}
