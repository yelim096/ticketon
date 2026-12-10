package kr.co.ticketon.auth.token;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import kr.co.ticketon.member.entity.Role;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import jakarta.servlet.http.HttpServletResponse;
import kr.co.ticketon.auth.dto.RefreshTokenDto;
import kr.co.ticketon.auth.token.JwtTokenProvider.TokenClaims;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.global.security.MemberPrincipal;
import kr.co.ticketon.global.util.ClientIpUtil;
import kr.co.ticketon.global.util.CookieUtil;
import kr.co.ticketon.global.util.HashUtil;
import kr.co.ticketon.member.entity.Member;
import kr.co.ticketon.member.entity.Role;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 로그인 기록(refresh_token 행) 기반 토큰 관리 + 인증 쿠키.
 *
 * access 토큰 : 서비스를 이용할 때 보여주는 인증토큰. 사용기한이 짧음 (30분)
 * refresh 토큰: access 토큰 만료 후 새 access 토큰을 받을 때 보여주는 토큰. 사용기한이 김 (14일)
 *
 * 두 토큰 모두 sid(로그인 기록 번호)를 품고 있고, 서버는 요청마다 그 기록이 DB 에 살아 있는지 확인한다.
 * → 로그아웃·비밀번호 변경·관리자 정지로 기록을 지우면 아직 만료 전인 access 토큰도 즉시 거절된다.
 *
 * 쿠키 (HttpOnly: 자바스크립트로 읽을 수 없음)
 *   access_token : Path=/api       API 요청에만 실림
 *   refresh_token: Path=/api/auth  재발급·로그아웃 요청에만 실림
 *
 * 새로고침 연타 대비 (화면을 새로 열 때마다 프런트가 POST /auth/refresh 를 부른다)
 *   1) access 토큰이 아직 넉넉히 남았으면(ROTATE_BEFORE 보다 많이) refresh 토큰을 교체하지 않고 그대로 둔다
 *      → 새로고침할 때마다 토큰이 바뀌지 않는다
 *   2) 교체 응답을 브라우저가 받기 전에 새로고침하면 서버만 새 토큰으로 바뀌고 브라우저에는 이전 토큰이 남는다.
 *      교체된 이전 토큰은 각각 REUSE_GRACE 동안 더 받아 주고 새 토큰을 다시 내려 준다 → 로그아웃되지 않는다
 *      (직전 토큰은 서버 메모리에만 잠깐 보관. 서버를 재시작하면 사라질 뿐 보안상 문제는 없다)
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TokenService {

    public static final String ACCESS_TOKEN_COOKIE = "access_token";
    public static final String REFRESH_TOKEN_COOKIE = "refresh_token";
    private static final String ACCESS_TOKEN_PATH = "/api";
    private static final String REFRESH_TOKEN_PATH = "/api/auth";

    /** access 토큰 남은 시간이 이보다 적을 때만 refresh 토큰을 교체한다 */
    private static final Duration ROTATE_BEFORE = Duration.ofMinutes(5);
    /** 교체 직후 이전 refresh 토큰을 받아 주는 시간 (응답을 못 받고 새로고침한 경우) */
    private static final Duration REUSE_GRACE = Duration.ofSeconds(30);

    private final JwtTokenProvider jwtTokenProvider;
    private final RefreshTokenRepository refreshTokenRepository;

    /**
     * 로그인 기록 번호(sid) → 유예 중인 이전 refresh 토큰 해시 → 받아 줄 마감 시각.
     * 직전 하나만 두면 연타 3개 이상에서 2번째 요청의 재교체가 원래 토큰의 유예를 덮어써 3번째가 재사용으로 오판된다.
     */
    private final Map<Long, Map<String, Instant>> recentlyRotated = new ConcurrentHashMap<>();

    /** HTTPS 에서만 쿠키 전송 (로컬 http 개발 시 false) */
    @Value("${app.cookie.secure}")
    private boolean cookieSecure;

    /** Lax: 다른 사이트에서 보내는 POST 요청에는 쿠키를 싣지 않는다 */
    @Value("${app.cookie.same-site}")
    private String cookieSameSite;

    /**
     * 로그인 성공 시: 로그인 기록을 새로 만들고 access·refresh 토큰을 발급해 쿠키로 내려준다.
     * 동시 로그인 불가(일반 회원): 이 회원의 다른 로그인 기록을 먼저 모두 지운다.
     * → 다른 기기의 access 토큰은 다음 요청에서 바로 거절되고(authenticate 가 기록 존재를 확인), refresh 도 실패해 로그아웃된다.
     * 관리자(ADMIN)는 여러 기기·브라우저에서 동시에 접속할 수 있다 (기존 로그인 기록을 지우지 않음).
     */
    @Transactional
    public void login(Member member, HttpServletResponse response) {
        if (member.getRole() != Role.ADMIN) {
            int others = refreshTokenRepository.deleteAllByMemberId(member.getId());
            if (others > 0) {
                log.info("동시 로그인 차단: 회원 {} 의 다른 기기 로그인 {}건 종료", member.getId(), others);
            }
        }
        LocalDateTime refreshExpiresAt = LocalDateTime.now().plus(jwtTokenProvider.getRefreshTokenValidity());
        // 저장해야 refresh_token_id(sid)가 생긴다
        RefreshToken record = refreshTokenRepository.save(new RefreshToken(member, refreshExpiresAt));
        issue(record, response);
    }

    /**
     * 요청에 붙은 access 토큰을 확인하고 인증 정보를 돌려준다. (JwtAuthenticationFilter 에서 호출)
     * 서명·만료·용도 + DB 의 로그인 기록 존재 여부 + 회원 상태를 모두 확인한다.
     * 권한(role)은 토큰이 아니라 DB 값을 쓰므로, 관리자가 권한을 바꾸면 바로 반영된다.
     *
     * @throws BusinessException TOKEN_EXPIRED / INVALID_TOKEN
     */
    @Transactional(readOnly = true)
    public MemberPrincipal authenticate(String accessToken) {
        TokenClaims claims = jwtTokenProvider.parse(accessToken, JwtTokenProvider.TYPE_ACCESS);

        RefreshToken record = refreshTokenRepository.findWithMember(claims.sid())
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_TOKEN)); // 로그아웃·강제 로그아웃된 기록
        Member member = record.getMember();

        if (!member.getId().equals(claims.memberId()) || record.isExpired(LocalDateTime.now()) || !member.isActive()) {
            throw new BusinessException(ErrorCode.INVALID_TOKEN);
        }
        return new MemberPrincipal(member.getId(), member.getRole());
    }

    /**
     * refresh 토큰이 유효하면 새 access·refresh 토큰으로 교체한다. (Refresh Token Rotation)
     * 잠금 안에서 같은 행의 해시를 바꾸므로, 같은 refresh 토큰으로 두 번 재발급할 수 없다.
     * 실패하면 쿠키를 지우고 REFRESH_TOKEN_INVALID → 프런트는 로그아웃 상태로 전환.
     *
     * 프런트 주의: 여러 요청이 동시에 401 을 받아도 refresh 는 한 번만 호출하고 나머지는 기다리게 한다.
     *
     * 재사용 감지: 이미 교체된(유예도 지난) 이전 토큰이 들어오면 탈취로 보고 그 로그인 기록을 지운다 (토큰 패밀리 폐기).
     * → 공격자가 먼저 재발급했더라도 그 세션까지 함께 끊긴다. 같은 회원의 다른 기기 기록은 지우지 않는다.
     * noRollbackFor: 실패 응답(BusinessException)을 던져도 기록 삭제는 커밋된다.
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public void refresh(String refreshToken, String accessToken, HttpServletResponse response) {
        try {
            RefreshToken record = lockValidRecord(refreshToken, true);
            if (!record.getMember().isActive()) {
                refreshTokenRepository.delete(record);
                throw new BusinessException(ErrorCode.REFRESH_TOKEN_INVALID);
            }
            // 브라우저가 최신 refresh 토큰을 갖고 있고 access 토큰도 넉넉하면 교체하지 않는다 (쿠키 그대로)
            // 직전 토큰(REUSE_GRACE)으로 들어온 경우는 브라우저에 최신 토큰이 없으므로 반드시 다시 내려 준다
            if (record.matches(HashUtil.sha256Hex(refreshToken)) && accessStillFresh(accessToken, record)) {
                return;
            }
            issue(record, response);
        } catch (BusinessException e) {
            clearCookies(response);
            throw new BusinessException(ErrorCode.REFRESH_TOKEN_INVALID);
        }
    }

    /**
     * 로그아웃: refresh 토큰을 확인해 해당 로그인 기록을 지우고 쿠키 삭제.
     * 토큰이 없거나 이미 무효여도 쿠키는 지운다.
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public void logout(String refreshToken, HttpServletResponse response) {
        try {
            // 로그아웃은 재사용 감지로 기록을 지우지 않는다 (이전 토큰이면 지금처럼 쿠키만 지운다)
            refreshTokenRepository.delete(lockValidRecord(refreshToken, false));
        } catch (BusinessException ignored) {
            // 이미 로그아웃됐거나 만료된 토큰 — 쿠키만 지운다
        }
        clearCookies(response);
    }

    /** 비밀번호 변경·탈퇴·정지·권한 변경: 모든 기기 강제 로그아웃 */
    @Transactional
    public void revokeAll(Long memberId) {
        refreshTokenRepository.deleteAllByMemberId(memberId);
    }

    /** 회원의 로그인 기기(유효한 로그인 기록) 목록. 관리자 회원 상세에서 사용 */
    @Transactional(readOnly = true)
    public List<RefreshTokenDto> getActiveTokens(Long memberId) {
        return refreshTokenRepository.findActiveByMemberId(memberId, LocalDateTime.now()).stream()
                .map(RefreshTokenDto::from)
                .toList();
    }

    public void clearCookies(HttpServletResponse response) {
        CookieUtil.deleteCookie(response, ACCESS_TOKEN_COOKIE, ACCESS_TOKEN_PATH, cookieSecure, cookieSameSite);
        CookieUtil.deleteCookie(response, REFRESH_TOKEN_COOKIE, REFRESH_TOKEN_PATH, cookieSecure, cookieSameSite);
    }

    /** 매일 04:30 만료된 로그인 기록 정리 */
    /** 만료된 로그인 기록 정리. 매일 04:30 CleanupScheduler 가 서버 한 대에서만 부른다 */
    @Transactional
    public void deleteExpiredTokens() {
        int deleted = refreshTokenRepository.deleteExpired(LocalDateTime.now());
        log.info("만료된 로그인 기록 {}건 삭제", deleted);
    }

    /**
     * 로그인 기록으로 access·refresh 토큰을 만들고, refresh 해시를 기록에 저장하고, 쿠키로 내려준다.
     * refresh 토큰의 최종 만료 시각은 로그인 때 정한 값을 그대로 쓴다.
     */
    private void issue(RefreshToken record, HttpServletResponse response) {
        Long memberId = record.getMember().getId();
        Instant accessExpiresAt = Instant.now().plus(jwtTokenProvider.getAccessTokenValidity());
        Instant refreshExpiresAt = record.getExpiresAt().atZone(ZoneId.systemDefault()).toInstant();

        String accessToken = jwtTokenProvider.issue(memberId, record.getId(), JwtTokenProvider.TYPE_ACCESS, accessExpiresAt);
        String refreshToken = jwtTokenProvider.issue(memberId, record.getId(), JwtTokenProvider.TYPE_REFRESH, refreshExpiresAt);

        // 교체되는 토큰은 REUSE_GRACE 동안만 더 받아 준다 (응답을 못 받고 새로고침한 경우 대비)
        Instant now = Instant.now();
        removeExpiredGrace(now);
        String previousHash = record.getTokenValue();
        if (previousHash != null && !previousHash.startsWith("pending:")) {
            rememberRotated(record.getId(), previousHash, now.plus(REUSE_GRACE));
        }

        // 토큰 원문 대신 해시를 저장 → 이전 refresh 토큰은 (위 짧은 유예 뒤) 사용 불가
        record.changeTokenValue(HashUtil.sha256Hex(refreshToken));

        CookieUtil.addHttpOnlyCookie(response, ACCESS_TOKEN_COOKIE, accessToken, ACCESS_TOKEN_PATH,
                untilNow(accessExpiresAt), cookieSecure, cookieSameSite);
        CookieUtil.addHttpOnlyCookie(response, REFRESH_TOKEN_COOKIE, refreshToken, REFRESH_TOKEN_PATH,
                untilNow(refreshExpiresAt), cookieSecure, cookieSameSite);
    }

    /**
     * 유예 기록 등록. 트랜잭션 안이면 커밋되지 않았을 때(롤백 등) 등록을 되돌린다.
     *
     * afterCommit 에서 등록하지 않고 바로 등록하는 이유: 커밋하면 행 잠금이 먼저 풀리고 afterCommit 은 그 뒤에 불린다.
     * 그 사이에 같은 이전 토큰으로 기다리던 요청(새로고침 연타)이 잠금을 잡으면 유예 기록이 아직 없어
     * '재사용'으로 판단되고 정상 사용자의 로그인 기록이 지워진다. 잠금이 풀리기 전에 등록해 두면 이 틈이 없다.
     */
    private void rememberRotated(Long sid, String previousHash, Instant until) {
        recentlyRotated.compute(sid, (key, hashes) -> {
            Map<String, Instant> target = hashes != null ? hashes : new ConcurrentHashMap<>();
            target.put(previousHash, until);
            return target;
        });
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_COMMITTED) {
                    return;
                }
                // 이 트랜잭션이 넣은 값만 지운다 (다른 이전 토큰의 유예는 그대로)
                recentlyRotated.computeIfPresent(sid, (key, hashes) -> {
                    hashes.remove(previousHash, until);
                    return hashes.isEmpty() ? null : hashes;
                });
            }
        });
    }

    /** 마감이 지난 유예 기록 정리. 키별 compute 로 지워 같은 sid 에 동시에 등록되는 값을 잃지 않는다 */
    private void removeExpiredGrace(Instant now) {
        for (Long sid : recentlyRotated.keySet()) {
            recentlyRotated.computeIfPresent(sid, (key, hashes) -> {
                hashes.values().removeIf(until -> until.isBefore(now));
                return hashes.isEmpty() ? null : hashes;
            });
        }
    }

    /**
     * refresh 토큰 검증 → 로그인 기록에 잠금 → 회원·만료·현재 해시 확인.
     * 하나라도 맞지 않으면 REFRESH_TOKEN_INVALID.
     *
     * 재사용 판단: 서명·만료가 유효하고 기록도 있는데, 해시가 현재 값과 다르고 유예(REUSE_GRACE) 목록에도 없는 경우.
     * revokeOnReuse 가 true 면(재발급) 그 로그인 기록을 지우고 감사 로그를 남긴다.
     */
    private RefreshToken lockValidRecord(String refreshToken, boolean revokeOnReuse) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new BusinessException(ErrorCode.REFRESH_TOKEN_INVALID);
        }
        TokenClaims claims;
        try {
            claims = jwtTokenProvider.parse(refreshToken, JwtTokenProvider.TYPE_REFRESH);
        } catch (BusinessException e) {
            throw new BusinessException(ErrorCode.REFRESH_TOKEN_INVALID);
        }

        RefreshToken record = refreshTokenRepository.lock(claims.sid())
                .orElseThrow(() -> new BusinessException(ErrorCode.REFRESH_TOKEN_INVALID));

        String tokenHash = HashUtil.sha256Hex(refreshToken);
        if (!record.getMember().getId().equals(claims.memberId())
                || record.isExpired(LocalDateTime.now())) {
            throw new BusinessException(ErrorCode.REFRESH_TOKEN_INVALID);
        }
        if (record.matches(tokenHash) || isJustRotated(record.getId(), tokenHash)) {
            return record;
        }

        // 이미 교체된 이전 토큰이 유예 뒤에 다시 들어옴 → 탈취된 토큰일 수 있다
        if (revokeOnReuse) {
            refreshTokenRepository.delete(record);
            recentlyRotated.remove(record.getId());
            log.warn("[AUDIT] refresh 토큰 재사용 감지 — 로그인 기록 폐기: memberId={}, sid={}, ip={}",
                    claims.memberId(), record.getId(), ClientIpUtil.current());
        }
        throw new BusinessException(ErrorCode.REFRESH_TOKEN_INVALID);
    }

    /** 방금(REUSE_GRACE 이내) 교체되어 브라우저가 아직 새 토큰을 못 받았을 수 있는 이전 토큰인지 */
    private boolean isJustRotated(Long sid, String tokenHash) {
        Map<String, Instant> hashes = recentlyRotated.get(sid);
        if (hashes == null) {
            return false;
        }
        Instant now = Instant.now();
        boolean matched = false;
        for (Map.Entry<String, Instant> entry : hashes.entrySet()) {
            if (entry.getValue().isAfter(now) && HashUtil.constantTimeEquals(entry.getKey(), tokenHash)) {
                matched = true;
            }
        }
        return matched;
    }

    /** 같은 로그인 기록의 access 토큰이 ROTATE_BEFORE 보다 오래 남아 있는지 (만료·위조·다른 기록이면 false) */
    private boolean accessStillFresh(String accessToken, RefreshToken record) {
        if (accessToken == null || accessToken.isBlank()) {
            return false;
        }
        try {
            TokenClaims claims = jwtTokenProvider.parse(accessToken, JwtTokenProvider.TYPE_ACCESS);
            return record.getId().equals(claims.sid())
                    && record.getMember().getId().equals(claims.memberId())
                    && claims.expiresAt().isAfter(Instant.now().plus(ROTATE_BEFORE));
        } catch (BusinessException e) {
            return false;
        }
    }

    private Duration untilNow(Instant expiresAt) {
        Duration duration = Duration.between(Instant.now(), expiresAt);
        return duration.isNegative() ? Duration.ZERO : duration;
    }
}
