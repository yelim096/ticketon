package kr.co.ticketon.support.service;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.member.entity.Member;
import kr.co.ticketon.member.repository.MemberRepository;
import kr.co.ticketon.support.dto.AdminInquiryResponse;
import kr.co.ticketon.support.dto.InquiryAnswerRequest;
import kr.co.ticketon.support.dto.InquiryCreateRequest;
import kr.co.ticketon.support.dto.InquiryResponse;
import kr.co.ticketon.support.entity.Inquiry;
import kr.co.ticketon.support.entity.InquiryStatus;
import kr.co.ticketon.support.repository.InquiryRepository;
import kr.co.ticketon.notification.dto.NotificationEvent;
import kr.co.ticketon.notification.entity.NotificationType;
import org.springframework.context.ApplicationEventPublisher;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InquiryService {

    private final InquiryRepository inquiryRepository;
    private final MemberRepository memberRepository;
    private final ApplicationEventPublisher eventPublisher;   // 답변 알림 (커밋 뒤 저장)

    //====사용자====

    //문의등록
    @Transactional
    public Long createInquiry(Long memberId, InquiryCreateRequest request) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        Inquiry inquiry = Inquiry.builder()
                .member(member)
                .title(request.title())
                .content(request.content())
                .build();
        return inquiryRepository.save(inquiry).getId();
    }

    // 내 문의 목록
    public List<InquiryResponse> getMyInquiries(Long memberId) {
        return inquiryRepository.findByMember_IdOrderByIdDesc(memberId)
                .stream()
                .map(InquiryResponse::from)
                .toList();
    }

    // 내 문의 상세
    public InquiryResponse getMyInquiry(Long memberId, Long inquiryId) {
        Inquiry inquiry = findInquiryById(inquiryId);

        if(!inquiry.isWrittenBy(memberId)) {
            throw new BusinessException(ErrorCode.INQUIRY_ACCESS_DENIED);
        }
        return InquiryResponse.from(inquiry);
    }

    //====관리자====

    //문의 목록 (상태·검색어는 선택. 검색어가 비어 있으면 전체)
    public Page<AdminInquiryResponse> getInquiries(InquiryStatus status, String keyword, int page, int size) {
        Pageable pageable = PageRequest.of(page, size);   // 정렬은 쿼리의 order by i.id desc
        String trimmed = keyword == null ? "" : keyword.trim();
        return inquiryRepository.search(status, trimmed, pageable)
                .map(AdminInquiryResponse::from);
    }

    // 문의 상세
    public AdminInquiryResponse getInquiry(Long inquiryId) {
        return AdminInquiryResponse.from(findInquiryById(inquiryId));
    }

    // 답변 등록·수정 (이미 답변이 있으면 덮어씀)
    @Transactional
    public void answerInquiry(Long inquiryId, InquiryAnswerRequest request) {
        Inquiry inquiry = findInquiryById(inquiryId);
        boolean edited = inquiry.getStatus() == InquiryStatus.ANSWERED;   // 이미 답변이 있었으면 "수정"
        inquiry.answer(request.answer());   // 변경 감지로 자동 UPDATE

        // 회원 알림 (이 트랜잭션이 커밋된 뒤 저장)
        eventPublisher.publishEvent(NotificationEvent.of(
                inquiry.getMember().getId(),
                NotificationType.INQUIRY_ANSWERED,
                edited ? "문의 답변이 수정되었어요" : "문의에 답변이 등록되었어요",
                "'" + inquiry.getTitle() + "' 문의에 " + (edited ? "답변이 수정되었습니다." : "답변이 등록되었습니다.")
                        + " 고객센터 > 1:1 문의에서 확인해 주세요."));
    }

    // ==== 공통 ====
    private Inquiry findInquiryById(Long inquiryId) {
        return inquiryRepository.findById(inquiryId)
                .orElseThrow(() -> new BusinessException(ErrorCode.INQUIRY_NOT_FOUND));
    }
}
