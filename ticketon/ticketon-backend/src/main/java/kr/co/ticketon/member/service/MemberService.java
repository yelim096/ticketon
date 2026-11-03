package kr.co.ticketon.member.service;

import java.time.LocalDateTime;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.servlet.http.HttpServletResponse;
import kr.co.ticketon.wishlist.service.WishlistService;
import kr.co.ticketon.auth.service.VerificationService;
import kr.co.ticketon.auth.token.TokenService;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.global.util.ClientIpUtil;
import kr.co.ticketon.global.util.NormalizeUtil;
import kr.co.ticketon.member.dto.MemberDto;
import kr.co.ticketon.member.dto.PasswordChangeRequest;
import kr.co.ticketon.member.entity.Member;
import kr.co.ticketon.member.entity.MemberStatus;
import kr.co.ticketon.member.entity.Role;
import kr.co.ticketon.member.entity.VerificationType;
import kr.co.ticketon.member.preference.MemberPreferenceService;
import kr.co.ticketon.member.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 로그인한 회원의 정보 조회·수정·비밀번호 변경·탈퇴 + 관리자 회원 관리(목록·상세·권한/상태 변경).
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberService {

    private static final int MAX_PAGE_SIZE = 50;

    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;
    private final VerificationService verificationService;
    private final TokenService tokenService;
    private final MemberPreferenceService preferenceService;
    private final WishlistService wishlistService;

    private static final String ADMIN_NICKNAME = "관리자";

    /** 최고 관리자 아이디 (app.admin.id). 이 계정의 권한(관리자)·상태(정상)는 바꿀 수 없다 */
    @Value("${app.admin.id:}")
    private String superAdminId;

    /**
     * 최초 관리자 생성 (WebConfig 의 firstManager 가 서버 시작 시 호출).
     * 관리자는 회원가입으로 만들 수 없으므로, 해당 아이디가 없을 때만 만든다. (이메일·휴대폰 없음)
     * 아이디 또는 비밀번호가 비어 있으면 만들지 않는다. (운영에서는 ADMIN_PASSWORD 환경변수로 반드시 바꾼다)
     */
    @Transactional
    public void superManagerCreate(String id, String password) {
        String adminId = NormalizeUtil.loginId(id);
        if (adminId == null || adminId.isBlank() || memberRepository.existsByLoginId(adminId)) {
            return;
        }
        // 관리자가 아직 없는데 ADMIN_PASSWORD 도 비어 있으면 조용히 넘어가지 않고 알려 준다
        if (password == null || password.isBlank()) {
            log.warn("관리자 계정({})이 없지만 ADMIN_PASSWORD 가 비어 있어 만들지 않았습니다. .env 에 ADMIN_PASSWORD 를 넣고 다시 시작하세요.", adminId);
            return;
        }
        Member admin = Member.create(adminId, null, passwordEncoder.encode(password), ADMIN_NICKNAME, null);
        admin.changeByAdmin(ADMIN_NICKNAME, Role.ADMIN, MemberStatus.ACTIVE);
        memberRepository.save(admin);
        log.info("초기 관리자 계정을 만들었습니다: {}", adminId);
    }

    public MemberDto getMyInfo(Long memberId) {
        return MemberDto.from(getActiveMember(memberId));
    }

    /**
     * 닉네임·이메일·휴대폰 수정.
     * - 이메일을 새로 등록하거나 바꾸면 이메일 인증(email-change), 휴대폰은 문자 인증(phone-change) 필요
     * - 빈 값("")으로 보내면 삭제. 단 비밀번호 찾기에 써야 하므로 이메일·휴대폰 중 하나는 남아 있어야 한다
     * - email 을 아예 보내지 않으면(null) 이메일은 그대로 둔다
     *
     * @param request nickname, email(선택), phone
     */
    @Transactional
    public MemberDto updateMyInfo(Long memberId, MemberDto request) {
        Member member = getActiveMember(memberId);
        String newEmail = request.getEmail() == null ? member.getEmail() : NormalizeUtil.email(request.getEmail());
        String newPhone = NormalizeUtil.phone(request.getPhone());

        // 마지막 남은 연락처는 지울 수 없다 (처음부터 둘 다 없는 최고 관리자 계정은 예외)
        boolean hadContact = member.getEmail() != null || member.getPhone() != null;
        if (hadContact && newEmail == null && newPhone == null) {
            throw new BusinessException(ErrorCode.LAST_CONTACT_REQUIRED);
        }
        if (newEmail != null && !Objects.equals(newEmail, member.getEmail())) {
            memberRepository.checkEmailAvailable(newEmail);
            verificationService.consumeVerified(VerificationType.EMAIL, newEmail);
        }
        if (newPhone != null && !Objects.equals(newPhone, member.getPhone())) {
            memberRepository.checkPhoneAvailable(newPhone);
            verificationService.consumeVerified(VerificationType.SMS, newPhone);
        }
        member.changeProfile(request.getNickname().trim(), newEmail, newPhone);
        changeAddressIfSent(member, request);
        if (request.getMarketingAgreed() != null) {
            member.changeMarketingConsent(request.getMarketingAgreed(), LocalDateTime.now());
        }
        return MemberDto.from(member);
    }

    /**
     * 주소 (선택). 셋 다 보내지 않으면(null) 그대로 두고, 빈 값으로 보내면 지운다.
     * 우편번호·상세 주소만 있고 기본 주소가 없으면 배송·확인에 쓸 수 없으므로 막는다.
     */
    private void changeAddressIfSent(Member member, MemberDto request) {
        if (request.getZipCode() == null && request.getAddress() == null && request.getAddressDetail() == null) {
            return;
        }
        String zipCode = trimToNull(request.getZipCode());
        String address = trimToNull(request.getAddress());
        String addressDetail = trimToNull(request.getAddressDetail());
        if (address == null && (zipCode != null || addressDetail != null)) {
            throw new BusinessException(ErrorCode.ADDRESS_REQUIRED);
        }
        member.changeAddress(zipCode, address, addressDetail);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * 비밀번호 변경. 다른 기기는 모두 로그아웃시키고, 지금 기기에는 새 토큰 쿠키를 발급해 로그인을 유지한다.
     */
    @Transactional
    public void changePassword(Long memberId, PasswordChangeRequest request, HttpServletResponse response) {
        Member member = getActiveMember(memberId);

        if (!passwordEncoder.matches(request.getCurrentPassword(), member.getPassword())) {
            throw new BusinessException(ErrorCode.PASSWORD_MISMATCH);
        }
        if (passwordEncoder.matches(request.getNewPassword(), member.getPassword())) {
            throw new BusinessException(ErrorCode.SAME_PASSWORD);
        }

        member.changePassword(passwordEncoder.encode(request.getNewPassword()));
        tokenService.revokeAll(memberId);
        tokenService.login(member, response);
        log.info("[AUDIT] 비밀번호 변경: memberId={}, ip={}", memberId, ClientIpUtil.current());
    }

    /**
     * 비밀번호 다시 확인 (회원정보 수정 화면 진입 전). 틀리면 PASSWORD_MISMATCH.
     * 무차별 대입은 IP 별 요청 제한(RateLimitFilter, 로그인과 같은 한도)으로 막는다.
     */
    public void verifyPassword(Long memberId, String password) {
        Member member = getActiveMember(memberId);
        if (!passwordEncoder.matches(password, member.getPassword())) {
            log.info("[AUDIT] 비밀번호 재확인 실패: memberId={}, ip={}", memberId, ClientIpUtil.current());
            throw new BusinessException(ErrorCode.PASSWORD_MISMATCH);
        }
    }

    /**
     * 탈퇴: 비밀번호 확인 → 모든 기기 로그아웃 → WITHDRAWN (회원정보는 1년간 보관) → 쿠키 삭제.
     * 1년이 지나면 MemberLifecycleService 가 개인정보·선호 장르를 파기한다. 즉시 파기는 고객센터 요청 → 관리자 처리.
     *
     * @param request password(현재 비밀번호)
     */
    @Transactional
    public void withdraw(Long memberId, MemberDto request, HttpServletResponse response) {
        Member member = getActiveMember(memberId);
        // 관리자 계정은 탈퇴 불가 (최고 관리자가 스스로 탈퇴해 관리자가 없어지는 것 방지)
        if (member.getRole() == Role.ADMIN) {
            throw new BusinessException(ErrorCode.ADMIN_WITHDRAW_NOT_ALLOWED);
        }
        if (!passwordEncoder.matches(request.getPassword(), member.getPassword())) {
            throw new BusinessException(ErrorCode.PASSWORD_MISMATCH);
        }

        preferenceService.deleteAll(memberId);
        wishlistService.deleteAll(memberId);
        tokenService.revokeAll(memberId);
        member.withdraw(LocalDateTime.now());
        tokenService.clearCookies(response);
        log.info("[AUDIT] 회원 탈퇴: memberId={}, ip={}", memberId, ClientIpUtil.current());
    }

    // ===================== 관리자 회원 관리 =====================

    /**
     * 회원 목록 (검색·상태 필터·페이징). 최근 가입 순.
     *
     * @param q      아이디·이메일·닉네임 검색어 (없으면 전체)
     * @param status 상태 필터 (없으면 전체)
     * @param page   0부터 시작
     */
    public Page<MemberDto> search(String q, MemberStatus status, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), MAX_PAGE_SIZE),
                Sort.by(Sort.Direction.DESC, "id"));
        return memberRepository.search(q == null ? "" : q.trim(), status, pageable).map(MemberDto::from);
    }

    /** 회원 상세 (탈퇴·정지 회원 포함) */
    public MemberDto getMember(Long memberId) {
        return MemberDto.from(findMember(memberId));
    }

    /**
     * 관리자 수정: 닉네임·권한·상태.
     * - 로그인한 관리자 본인의 권한을 내리거나 정지할 수 없다.
     * - 상태를 WITHDRAWN 으로 바꿀 수는 없다. 탈퇴는 withdrawByAdmin(관리자 탈퇴 처리) 또는 회원 본인 탈퇴로만.
     * - 권한이나 상태가 바뀌면 그 회원의 모든 로그인 기록을 지워 강제 로그아웃시킨다.
     *
     * @param actorId 요청한 관리자 ID
     * @param request nickname, role, status
     */
    @Transactional
    public MemberDto changeByAdmin(Long actorId, Long memberId, MemberDto request) {
        if (request.getStatus() == MemberStatus.WITHDRAWN) {
            throw new BusinessException(ErrorCode.INVALID_MEMBER_STATUS);
        }
        if (actorId.equals(memberId)
                && (request.getRole() != Role.ADMIN || request.getStatus() != MemberStatus.ACTIVE)) {
            throw new BusinessException(ErrorCode.ADMIN_SELF_CHANGE);
        }

        Member member = findMember(memberId);
        if (member.isWithdrawn()) {
            throw new BusinessException(ErrorCode.INVALID_MEMBER_STATUS);
        }
        if (isSuperAdmin(member)
                && (request.getRole() != Role.ADMIN || request.getStatus() != MemberStatus.ACTIVE)) {
            throw new BusinessException(ErrorCode.SUPER_ADMIN_FIXED);
        }

        boolean authorityChanged = member.getRole() != request.getRole() || member.getStatus() != request.getStatus();
        Role beforeRole = member.getRole();
        MemberStatus beforeStatus = member.getStatus();
        member.changeByAdmin(request.getNickname().trim(), request.getRole(), request.getStatus());
        if (beforeStatus != request.getStatus()) {
            // 상태를 바꾼 관리자·시각을 회원 정보에 남긴다 (관리자 회원 상세의 상태 뱃지 옆에 표시)
            member.recordStatusChange(findMember(actorId).getLoginId(), LocalDateTime.now());
        }
        if (authorityChanged) {
            tokenService.revokeAll(memberId);
            // 누가 언제 권한·상태를 바꿨는지 (분쟁·사고 때 추적용)
            log.info("[AUDIT] 관리자 회원 수정: actorId={}, memberId={}, role {}→{}, status {}→{}, ip={}",
                    actorId, memberId, beforeRole, request.getRole(), beforeStatus, request.getStatus(),
                    ClientIpUtil.current());
        }
        return MemberDto.from(member);
    }

    /**
     * 관리자 탈퇴 처리 (강제 탈퇴). 회원 본인 탈퇴와 같은 처리를 비밀번호 확인 없이 한다.
     * - 선호 장르 삭제, 모든 기기 로그아웃, 이메일·휴대폰 삭제 후 WITHDRAWN (되돌릴 수 없음)
     * - 로그인한 관리자 본인, 다른 관리자 계정은 탈퇴 처리할 수 없다 (먼저 권한을 회원으로 변경)
     *
     * @param actorId 요청한 관리자 ID
     */
    @Transactional
    public MemberDto withdrawByAdmin(Long actorId, Long memberId) {
        if (actorId.equals(memberId)) {
            throw new BusinessException(ErrorCode.ADMIN_SELF_CHANGE);
        }
        Member member = findMember(memberId);
        if (member.isWithdrawn()) {
            throw new BusinessException(ErrorCode.MEMBER_ALREADY_WITHDRAWN);
        }
        if (member.getRole() == Role.ADMIN) {
            throw new BusinessException(ErrorCode.ADMIN_WITHDRAW_NOT_ALLOWED);
        }

        preferenceService.deleteAll(memberId);
        wishlistService.deleteAll(memberId);
        tokenService.revokeAll(memberId);
        LocalDateTime now = LocalDateTime.now();
        member.withdraw(now);
        member.recordStatusChange(findMember(actorId).getLoginId(), now);
        log.info("[AUDIT] 관리자 탈퇴 처리: actorId={}, memberId={}, ip={}", actorId, memberId, ClientIpUtil.current());
        return MemberDto.from(member);
    }

    /**
     * 탈퇴 회원 개인정보 즉시 파기 (회원이 고객센터·이메일로 요청한 경우 관리자가 처리).
     * 보관 기간(1년)을 기다리지 않고 MemberLifecycleService 와 같은 파기를 바로 한다. 되돌릴 수 없다.
     */
    @Transactional
    public MemberDto purgeWithdrawnByAdmin(Long actorId, Long memberId) {
        Member member = findMember(memberId);
        if (!member.isWithdrawn()) {
            throw new BusinessException(ErrorCode.MEMBER_NOT_WITHDRAWN); // 탈퇴한 회원만 파기할 수 있다
        }
        if (!member.isPersonalInfoPurged()) {
            preferenceService.deleteAll(memberId);
            member.purgePersonalInfo();
            log.info("[AUDIT] 탈퇴 회원 개인정보 즉시 파기: actorId={}, memberId={}, ip={}",
                    actorId, memberId, ClientIpUtil.current());
        }
        return MemberDto.from(member);
    }

    /** 최고 관리자(app.admin.id) 계정인지 */
    private boolean isSuperAdmin(Member member) {
        return superAdminId != null && !superAdminId.isBlank()
                && NormalizeUtil.loginId(superAdminId).equals(member.getLoginId());
    }

    private Member findMember(Long memberId) {
        return memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
    }

    private Member getActiveMember(Long memberId) {
        Member member = memberRepository.findById(memberId)
                .filter(found -> !found.isWithdrawn())
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        if (member.isSuspended()) {
            throw new BusinessException(ErrorCode.MEMBER_SUSPENDED);
        }
        return member;
    }
}
