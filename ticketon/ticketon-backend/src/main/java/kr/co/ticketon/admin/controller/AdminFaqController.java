package kr.co.ticketon.admin.controller;

import kr.co.ticketon.support.dto.FaqRequest;
import kr.co.ticketon.support.dto.FaqResponse;
import kr.co.ticketon.support.service.FaqService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/faqs")
@RequiredArgsConstructor
public class AdminFaqController {

    private final FaqService faqService;

    //전체 목록
    @GetMapping
    public ResponseEntity<List<FaqResponse>> getAllFaqs(){
        return ResponseEntity.ok(faqService.getAllFaqs());
    }

    //경로 변수 값 불러와서 FAQ 조회
    @GetMapping("/{id}")
    public ResponseEntity<FaqResponse> getFaq(@PathVariable Long id) {
        return ResponseEntity.ok(faqService.getFaq(id));
    }

    // 등록
    @PostMapping
    public ResponseEntity<Long> createFaq(@RequestBody FaqRequest request) {
        System.out.println("AdminFaqController 컨트롤러 createFaq 실행");
        Long id = faqService.createFaq(request);
        return ResponseEntity.ok(id);
    }

    //수정
    @PutMapping("/{id}")
    public ResponseEntity<Void> updateFaq(@PathVariable Long id, @RequestBody FaqRequest request) {
        faqService.updateFaq(id, request);
        return ResponseEntity.ok().build();
    }

    // 숨김처리
    @PatchMapping("/{id}/hide")
    public ResponseEntity<Void> hideFaq(@PathVariable Long id) {
        faqService.hideFaq(id);
        return ResponseEntity.ok().build();
    }

    //다시 노출
    @PatchMapping ("/{id}/show")
    public ResponseEntity<Void> showFaq(@PathVariable Long id) {
        faqService.showFaq(id);
        return ResponseEntity.ok().build();
    }

}
