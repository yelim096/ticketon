package kr.co.ticketon.auth.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.member.entity.Member;

/**
 * TokenService 재발급(Refresh Token Rotation)·재사용 감지 단위 테스트.
 * 저장소는 메모리 Map 으로 흉내 내고, JWT 는 실제 JwtTokenProvider 로 만든다.
 */
class TokenServiceTest {

    private static final long MEMBER_ID = 10L;
    private static final long SID = 1L;

    private RefreshTokenRepository repository;
    private TokenService tokenService;
    private Member member;
    /** 로그인 기록 (refresh_token 테이블 흉내) */
    private final Map<Long, RefreshToken> store = new HashMap<>();

    @BeforeEach
    void setUp() {
        String secret = Base64.getEncoder()
                .encodeToString("ticketon-test-secret-key-0123456789".getBytes(StandardCharsets.UTF_8));
        JwtTokenProvider jwtTokenProvider = new JwtTokenProvider(secret, Duration.ofMinutes(30), Duration.ofDays(14));

        repository = mock(RefreshTokenRepository.class);
        when(repository.save(any(RefreshToken.class))).thenAnswer(invocation -> {
            RefreshToken record = invocation.getArgument(0);
            ReflectionTestUtils.setField(record, "id", SID);
            store.put(SID, record);
            return record;
        });
        when(repository.lock(anyLong())).thenAnswer(invocation -> Optional.ofNullable(store.get(invocation.<Long>getArgument(0))));
        doAnswer(invocation -> store.remove(invocation.<RefreshToken>getArgument(0).getId()))
                .when(repository).delete(any(RefreshToken.class));

        tokenService = new TokenService(jwtTokenProvider, repository);
        ReflectionTestUtils.setField(tokenService, "cookieSecure", false);
        ReflectionTestUtils.setField(tokenService, "cookieSameSite", "Lax");

        member = Member.create("tester", "tester@example.com", "{noop}pw", "테스터", null);
        ReflectionTestUtils.setField(member, "id", MEMBER_ID);
    }

    @Test
    @DisplayName("유예(30초) 안의 이전 토큰 → 재발급 성공, 로그인 기록 유지")
    void previousTokenWithinGrace_isAccepted() {
        String first = login();
        String second = refresh(first);
        assertThat(second).isNotEqualTo(first);

        // 응답을 못 받고 새로고침 → 이전 토큰으로 다시 요청
        String third = refresh(first);

        assertThat(third).isNotBlank();
        assertThat(store).containsKey(SID);
        verify(repository, never()).delete(any(RefreshToken.class));
    }

    @Test
    @DisplayName("같은 토큰으로 연타 3회 이상 → 모두 성공, 어느 응답의 토큰이 쿠키에 남아도 다음 재발급 성공")
    void sameTokenBurst_allAccepted() {
        String first = login();
        String second = refresh(first);
        // 2번째 요청이 다시 교체해도 first 의 유예가 덮어써지지 않아야 한다
        String third = refresh(first);
        String fourth = refresh(first);
        String fifth = refresh(first);

        assertThat(store).containsKey(SID);
        verify(repository, never()).delete(any(RefreshToken.class));
        // 브라우저에는 응답 도착 순서에 따라 아무 토큰이나 남을 수 있다
        for (String cookie : List.of(second, third, fourth, fifth)) {
            assertThat(refresh(cookie)).isNotBlank();
        }
        assertThat(store).containsKey(SID);
    }

    @Test
    @DisplayName("유예 밖의 이전 토큰 → REFRESH_TOKEN_INVALID, 로그인 기록 삭제")
    void previousTokenAfterGrace_revokesRecord() throws Exception {
        String first = login();
        refresh(first);
        expireGrace();
        clearInvocations(repository);

        assertInvalid(() -> tokenService.refresh(first, null, new MockHttpServletResponse()));

        assertThat(store).doesNotContainKey(SID);
        verify(repository).delete(any(RefreshToken.class));
        // 같은 회원의 다른 기기 기록은 지우지 않는다
        verify(repository, never()).deleteAllByMemberId(anyLong());
    }

    @Test
    @DisplayName("재사용 감지 직후 최신 토큰으로 재발급 → 실패 (기록이 없으므로)")
    void latestTokenAfterReuseDetected_fails() throws Exception {
        String first = login();
        String latest = refresh(first);
        expireGrace();

        assertInvalid(() -> tokenService.refresh(first, null, new MockHttpServletResponse()));
        assertInvalid(() -> tokenService.refresh(latest, null, new MockHttpServletResponse()));
    }

    @Test
    @DisplayName("재사용 감지 실패 응답에서도 쿠키를 지운다")
    void reuseDetected_clearsCookies() throws Exception {
        String first = login();
        refresh(first);
        expireGrace();

        MockHttpServletResponse response = new MockHttpServletResponse();
        assertInvalid(() -> tokenService.refresh(first, null, response));

        assertThat(response.getHeaders(HttpHeaders.SET_COOKIE))
                .anyMatch(cookie -> cookie.startsWith(TokenService.REFRESH_TOKEN_COOKIE + "=;") && cookie.contains("Max-Age=0"));
    }

    @Test
    @DisplayName("로그아웃은 그대로: 유예 밖의 이전 토큰이면 쿠키만 지우고 기록은 남긴다")
    void logoutWithStaleToken_keepsRecord() throws Exception {
        String first = login();
        refresh(first);
        expireGrace();

        tokenService.logout(first, new MockHttpServletResponse());

        assertThat(store).containsKey(SID);
    }

    @Test
    @DisplayName("로그아웃: 최신 토큰이면 기록 삭제")
    void logoutWithLatestToken_deletesRecord() {
        String first = login();
        String latest = refresh(first);

        tokenService.logout(latest, new MockHttpServletResponse());

        assertThat(store).doesNotContainKey(SID);
    }

    // ----- P1-5: 유예 기록은 커밋되지 않으면 되돌린다 -----

    @Test
    @DisplayName("교체가 롤백되면 유예 기록을 지운다")
    void rotationRolledBack_removesGrace() {
        String first = login();

        inTransaction(TransactionSynchronization.STATUS_ROLLED_BACK, () -> refresh(first));

        assertThat(recentlyRotated()).doesNotContainKey(SID);
    }

    @Test
    @DisplayName("교체가 커밋되면 유예 기록이 남는다 (잠금이 풀리기 전에 이미 등록돼 있음)")
    void rotationCommitted_keepsGrace() {
        String first = login();

        inTransaction(TransactionSynchronization.STATUS_COMMITTED, () -> {
            refresh(first);
            // 커밋(=행 잠금 해제) 전에 이미 보여야 기다리던 요청이 재사용으로 오판하지 않는다
            assertThat(recentlyRotated()).containsKey(SID);
        });

        assertThat(recentlyRotated()).containsKey(SID);
    }

    @Test
    @DisplayName("롤백되면 바로 전 유예 기록으로 되돌린다")
    void rotationRolledBack_restoresPreviousGrace() {
        String first = login();
        String second = refresh(first);
        Map<String, Instant> before = Map.copyOf(recentlyRotated().get(SID));

        inTransaction(TransactionSynchronization.STATUS_ROLLED_BACK, () -> refresh(second));

        assertThat(recentlyRotated().get(SID)).isEqualTo(before);
    }

    // ----- 도우미 -----

    /** 트랜잭션 동기화를 켜고 body 를 실행한 뒤, 주어진 결과로 afterCompletion 을 부른다 */
    private static void inTransaction(int completionStatus, Runnable body) {
        TransactionSynchronizationManager.initSynchronization();
        try {
            body.run();
            List<TransactionSynchronization> synchronizations = TransactionSynchronizationManager.getSynchronizations();
            if (completionStatus == TransactionSynchronization.STATUS_COMMITTED) {
                synchronizations.forEach(TransactionSynchronization::afterCommit);
            }
            synchronizations.forEach(s -> s.afterCompletion(completionStatus));
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @SuppressWarnings("unchecked")
    private Map<Long, Map<String, Instant>> recentlyRotated() {
        return (Map<Long, Map<String, Instant>>) ReflectionTestUtils.getField(tokenService, "recentlyRotated");
    }

    private String login() {
        MockHttpServletResponse response = new MockHttpServletResponse();
        tokenService.login(member, response);
        return refreshCookie(response);
    }

    private String refresh(String refreshToken) {
        MockHttpServletResponse response = new MockHttpServletResponse();
        tokenService.refresh(refreshToken, null, response);
        return refreshCookie(response);
    }

    private static String refreshCookie(MockHttpServletResponse response) {
        List<String> cookies = response.getHeaders(HttpHeaders.SET_COOKIE);
        String prefix = TokenService.REFRESH_TOKEN_COOKIE + "=";
        return cookies.stream()
                .filter(cookie -> cookie.startsWith(prefix))
                .reduce((a, b) -> b)
                .map(cookie -> cookie.substring(prefix.length(), cookie.indexOf(';')))
                .orElseThrow();
    }

    /** 유예 기록의 마감 시각을 과거로 바꿔 30초가 지난 상황을 만든다 */
    private void expireGrace() {
        Map<String, Instant> hashes = recentlyRotated().get(SID);
        assertThat(hashes).as("교체 직후에는 유예 기록이 있어야 한다").isNotEmpty();
        hashes.replaceAll((hash, until) -> Instant.now().minusSeconds(1));
    }

    private static void assertInvalid(Runnable call) {
        assertThatThrownBy(call::run)
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.REFRESH_TOKEN_INVALID);
    }
}
