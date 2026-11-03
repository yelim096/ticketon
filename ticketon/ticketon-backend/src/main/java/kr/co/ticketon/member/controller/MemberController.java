package kr.co.ticketon.member.controller;

import java.util.List;

import org.springframework.data.web.PagedModel;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import kr.co.ticketon.auth.dto.RefreshTokenDto;
import kr.co.ticketon.auth.token.TokenService;
import kr.co.ticketon.global.response.ApiResponse;
import kr.co.ticketon.global.security.MemberPrincipal;
import kr.co.ticketon.global.util.ClientIpUtil;
import kr.co.ticketon.member.dto.MemberDto;
import kr.co.ticketon.member.dto.PasswordChangeRequest;
import kr.co.ticketon.member.entity.MemberStatus;
import kr.co.ticketon.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 회원 API
 * - /api/members/me/** : 내 정보 (로그인 필요)
 * - /api/admin/members/** : 관리자 회원 관리 (ADMIN 만, SecurityConfig 에서 제한)
 */
@Slf4j
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class MemberController {

    private final MemberService memberService;
    private final TokenService tokenService;

    // ===================== 내 정보 =====================

    /** 내 정보 조회. 새로고침 후 로그인 상태 복원(헤더 사용자 메뉴)에도 사용 */
    @GetMapping("/members/me")
    public ApiResponse<MemberDto> getMyInfo(@AuthenticationPrincipal MemberPrincipal principal) {
        return ApiResponse.ok(memberService.getMyInfo(principal.getMemberId()));
    }

    /** 닉네임·전화번호 수정. 요청: { nickname, phone } */
    @PatchMapping("/members/me")
    public ApiResponse<MemberDto> updateMyInfo(@AuthenticationPrincipal MemberPrincipal principal,
                                               @Validated(MemberDto.Update.class) @RequestBody MemberDto request) {
        return ApiResponse.ok(memberService.updateMyInfo(principal.getMemberId(), request));
    }

    /** 비밀번호 변경. 요청: { currentPassword, newPassword }. 성공 시 새 토큰 쿠키로 교체 */
    @PatchMapping("/members/me/password")
    public ApiResponse<Void> changePassword(@AuthenticationPrincipal MemberPrincipal principal,
                                            @Valid @RequestBody PasswordChangeRequest request,
                                            HttpServletResponse response) {
        memberService.changePassword(principal.getMemberId(), request, response);
        return ApiResponse.ok();
    }

    /**
     * 비밀번호 다시 확인 (회원정보 수정 화면에 들어가기 전). 요청: { password }
     * 맞으면 200, 틀리면 400 PASSWORD_MISMATCH. 값을 바꾸지는 않는다.
     */
    @PostMapping("/members/me/password/verify")
    public ApiResponse<Void> verifyPassword(@AuthenticationPrincipal MemberPrincipal principal,
                                            @Validated(MemberDto.Withdraw.class) @RequestBody MemberDto request) {
        memberService.verifyPassword(principal.getMemberId(), request.getPassword());
        return ApiResponse.ok();
    }

    /** 회원 탈퇴. 요청: { password }. 성공 시 인증 쿠키 삭제 */
    @PostMapping("/members/me/withdrawal")
    public ApiResponse<Void> withdraw(@AuthenticationPrincipal MemberPrincipal principal,
                                      @Validated(MemberDto.Withdraw.class) @RequestBody MemberDto request,
                                      HttpServletResponse response) {
        memberService.withdraw(principal.getMemberId(), request, response);
        return ApiResponse.ok();
    }

    // ===================== 관리자 회원 관리 =====================

    /**
     * 회원 목록. 예) GET /api/admin/members?q=kim&status=ACTIVE&page=0&size=10
     * 응답 data: { content: [MemberDto...], page: { size, number, totalElements, totalPages } }
     */
    @GetMapping("/admin/members")
    public ApiResponse<PagedModel<MemberDto>> searchMembers(
            @RequestParam(defaultValue = "") String q,
            @RequestParam(required = false) MemberStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(new PagedModel<>(memberService.search(q, status, page, size)));
    }

    /** 회원 상세 */
    @GetMapping("/admin/members/{memberId}")
    public ApiResponse<MemberDto> getMember(@PathVariable Long memberId) {
        return ApiResponse.ok(memberService.getMember(memberId));
    }

    /**
     * 회원 수정 (닉네임·권한·상태). 요청: { nickname, role: USER|ADMIN, status: ACTIVE|SUSPENDED }
     * 권한·상태가 바뀌면 그 회원은 모든 기기에서 즉시 로그아웃된다.
     */
    @PutMapping("/admin/members/{memberId}")
    public ApiResponse<MemberDto> changeMember(@AuthenticationPrincipal MemberPrincipal principal,
                                               @PathVariable Long memberId,
                                               @Validated(MemberDto.AdminEdit.class) @RequestBody MemberDto request) {
        return ApiResponse.ok(memberService.changeByAdmin(principal.getMemberId(), memberId, request));
    }

    /**
     * 관리자 탈퇴 처리 (강제 탈퇴, 되돌릴 수 없음). 응답: 탈퇴 처리된 MemberDto
     * 관리자 본인·다른 관리자 계정은 불가
     */
    @PostMapping("/admin/members/{memberId}/withdrawal")
    public ApiResponse<MemberDto> withdrawMember(@AuthenticationPrincipal MemberPrincipal principal,
                                                 @PathVariable Long memberId) {
        return ApiResponse.ok(memberService.withdrawByAdmin(principal.getMemberId(), memberId));
    }

    /**
     * 탈퇴 회원 개인정보 즉시 파기 (회원의 파기 요청 처리, 되돌릴 수 없음). 응답: 파기된 MemberDto
     * 탈퇴 회원은 원래 탈퇴 후 1년간 정보를 보관한 뒤 자동 파기된다.
     */
    @PostMapping("/admin/members/{memberId}/purge")
    public ApiResponse<MemberDto> purgeMember(@AuthenticationPrincipal MemberPrincipal principal,
                                              @PathVariable Long memberId) {
        return ApiResponse.ok(memberService.purgeWithdrawnByAdmin(principal.getMemberId(), memberId));
    }

    /** 회원의 로그인 기기(로그인 기록) 목록 → RefreshTokenDto[] (토큰 값은 응답에 포함되지 않음) */
    @GetMapping("/admin/members/{memberId}/tokens")
    public ApiResponse<List<RefreshTokenDto>> getMemberTokens(@PathVariable Long memberId) {
        return ApiResponse.ok(tokenService.getActiveTokens(memberId));
    }

    /** 강제 로그아웃: 회원의 모든 로그인 기록 삭제 */
    @DeleteMapping("/admin/members/{memberId}/tokens")
    public ApiResponse<Void> revokeMemberTokens(@AuthenticationPrincipal MemberPrincipal principal,
                                                @PathVariable Long memberId) {
        tokenService.revokeAll(memberId);
        log.info("[AUDIT] 관리자 강제 로그아웃: actorId={}, memberId={}, ip={}",
                principal.getMemberId(), memberId, ClientIpUtil.current());
        return ApiResponse.ok();
    }

}
