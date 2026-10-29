package kr.co.ticketon.admin.dto;

import org.springframework.data.web.PagedModel;

// 회원 포인트 화면: 현재 잔액 + 이력 목록(페이지)
public record AdminMemberPointResponse(
        Long memberId,
        Long pointBalance,
        PagedModel<AdminPointHistoryResponse> histories
) {
}