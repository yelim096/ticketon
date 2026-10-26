package kr.co.ticketon.support.service;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.member.entity.Member;
import kr.co.ticketon.member.repository.MemberRepository;
import kr.co.ticketon.support.dto.AdminNoticeResponse;
import kr.co.ticketon.support.dto.NoticeRequest;
import kr.co.ticketon.support.dto.NoticeResponse;
import kr.co.ticketon.support.entity.Notice;
import kr.co.ticketon.support.entity.NoticeStatus;
import kr.co.ticketon.support.repository.NoticeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NoticeService {

    private final NoticeRepository noticeRepository;
    private final MemberRepository memberRepository;   // 곽예림 님 Repository (작성자 조회만)

    // ==== 사용자 ====

    // 공지 목록 (노출만, 상단 고정 먼저 → 최신순)
    public Page<NoticeResponse> getNotices(int page, int size) {
        return noticeRepository
                .findByStatusOrderByPinnedDescCreatedAtDescIdDesc(NoticeStatus.ACTIVE, PageRequest.of(page, size))
                .map(NoticeResponse::from);
    }

    // 공지 상세 (조회수 +1). 없는 공지이거나 숨김이면 404
    @Transactional
    public NoticeResponse getNotice(Long noticeId) {
        if (noticeRepository.increaseViewCount(noticeId) == 0) {
            throw new BusinessException(ErrorCode.NOTICE_NOT_FOUND);
        }
        return NoticeResponse.from(findWithMember(noticeId));   // +1 된 조회수로 응답
    }

    // ==== 관리자 ====

    // 공지 목록 (상태·검색어는 선택)
    public Page<AdminNoticeResponse> getAdminNotices(NoticeStatus status, String keyword, int page, int size) {
        String trimmed = keyword == null ? "" : keyword.trim();
        return noticeRepository.search(status, trimmed, PageRequest.of(page, size))
                .map(AdminNoticeResponse::from);
    }

    // 공지 상세 (숨김 포함, 조회수는 올리지 않음)
    public AdminNoticeResponse getAdminNotice(Long noticeId) {
        return AdminNoticeResponse.from(findWithMember(noticeId));
    }

    // 등록 → 새 공지 ID. 작성자 = 로그인한 관리자
    @Transactional
    public Long createNotice(Long writerId, NoticeRequest request) {
        Member writer = memberRepository.findById(writerId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        return noticeRepository.save(request.toEntity(writer)).getId();
    }

    @Transactional
    public void updateNotice(Long noticeId, NoticeRequest request) {
        Notice notice = findNotice(noticeId);
        notice.update(request.title(), request.content(), request.pinned());   // 변경 감지로 자동 UPDATE
    }

    @Transactional
    public void hideNotice(Long noticeId) {
        findNotice(noticeId).hide();
    }

    @Transactional
    public void showNotice(Long noticeId) {
        findNotice(noticeId).show();
    }

    // ==== 공통 ====

    private Notice findNotice(Long noticeId) {
        return noticeRepository.findById(noticeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOTICE_NOT_FOUND));
    }

    private Notice findWithMember(Long noticeId) {
        return noticeRepository.findWithMemberById(noticeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOTICE_NOT_FOUND));
    }
}