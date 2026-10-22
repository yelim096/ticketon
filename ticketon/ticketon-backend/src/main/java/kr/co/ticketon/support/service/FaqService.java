package kr.co.ticketon.support.service;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.support.dto.FaqRequest;
import kr.co.ticketon.support.dto.FaqResponse;
import kr.co.ticketon.support.entity.Faq;
import kr.co.ticketon.support.entity.FaqStatus;
import kr.co.ticketon.support.repository.FaqRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FaqService {
    private final FaqRepository faqRepository;

    public List<FaqResponse> getActiveFaqs(){
        return faqRepository.findByStatusOrderBySortOrderAsc(FaqStatus.ACTIVE)
                .stream()
                .map(FaqResponse::from)
                .toList();
    }

    //관리자용
    public List<FaqResponse> getAllFaqs(){
        return faqRepository.findAll()
                .stream()
                .map(FaqResponse::from)
                .toList();
    }

    //FAQ 1개 조회
    public FaqResponse getFaq(Long id) {
        Faq faq = findFaqById(id);
        return FaqResponse.from(faq);
    }

    @Transactional
    public Long createFaq(FaqRequest request) {
        System.out.println("FaqService 서비스 createFaq 실행");
        Faq faq = request.toEntity();
        Faq saved = faqRepository.save(faq);
        return saved.getId();
    }

    @Transactional
    public void updateFaq(Long id, FaqRequest request) {
        Faq faq = findFaqById(id);
        faq.update(request.category(), request.question(), request.answer(), request.sortOrder());
    }

    @Transactional
    public void hideFaq(Long id) {
        Faq faq = findFaqById(id);
        faq.hide();
    }

    @Transactional
    public void showFaq(Long id) {
        Faq faq = findFaqById(id);
        faq.show();
    }

    private Faq findFaqById(Long id) {
        return faqRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.FAQ_NOT_FOUND));
    }


}
