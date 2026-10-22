package kr.co.ticketon.admin.service;

import kr.co.ticketon.admin.dto.DashboardResponse;
import kr.co.ticketon.member.entity.MemberStatus;
import kr.co.ticketon.member.repository.MemberRepository;
import kr.co.ticketon.support.dto.AdminInquiryResponse;
import kr.co.ticketon.support.entity.InquiryStatus;
import kr.co.ticketon.support.repository.InquiryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminDashboardService {

    private static final int RECENT_SIZE = 5;

    private final MemberRepository memberRepository;
    private final InquiryRepository inquiryRepository;

    public DashboardResponse getDashboard() {
        LocalDateTime startOfToday = LocalDate.now().atStartOfDay();   // 오늘 0시

        // 최근 문의 5건 (상태 상관없이 최신순)
        List<AdminInquiryResponse> recentInquiries = inquiryRepository
                .findAllByOrderByIdDesc(PageRequest.of(0, RECENT_SIZE))
                .map(AdminInquiryResponse::from)
                .getContent();

        return new DashboardResponse(
                // 예매·결제: 박지민 님(예매), 연승혁 님(결제) 코드가 나오면 연결
                0L, null,
                0L, null,
                0L, 0L,

                // 회원
                memberRepository.countByCreatedAtGreaterThanEqual(startOfToday),
                memberRepository.countByStatusNot(MemberStatus.WITHDRAWN),

                // 1:1 문의
                inquiryRepository.countByStatus(InquiryStatus.WAITING),
                recentInquiries
        );
    }
}