package kr.co.ticketon.auth.token;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;

/**
 * JWT 발급·검증 (jjwt 0.13).
 *
 * 토큰 안의 정보 (claims)
 *   sub  : 회원 ID (member_id)
 *   sid  : 로그인 기록 번호 (refresh_token_id) — 같은 로그인에서 나온 액세스·리프레시 토큰을 묶는다
 *   type : access(서비스 이용권, 짧음) / refresh(이용권 재발급용, 김)
 *   jti  : 무작위 UUID — 같은 초에 발급해도 토큰 값이 겹치지 않게 한다
 *
 * 토큰만 믿지 않고 sid 로 DB 의 로그인 기록까지 확인하는 것은 TokenService 가 한다.
 */
@Component
public class JwtTokenProvider {

    public static final String TYPE_ACCESS = "access";
    public static final String TYPE_REFRESH = "refresh";
    private static final String CLAIM_SID = "sid";
    private static final String CLAIM_TYPE = "type";

    /** 토큰에서 꺼낸 회원 ID 와 로그인 기록 번호 */
    /** expiresAt: 토큰 만료 시각 (refresh 요청 때 access 토큰이 아직 넉넉히 남았는지 보는 데 사용) */
    public record TokenClaims(Long memberId, Long sid, Instant expiresAt) {
    }

    // JWT 서명 생성과 서명 검증에 공통으로 사용하는 HMAC 비밀 키
    private final SecretKey key;
    private final Duration accessTokenValidity;
    private final Duration refreshTokenValidity;

    /**
     * @param secret               app.jwt.secret: Base64 로 인코딩된 HMAC 키 (디코딩 후 32바이트 이상)
     * @param accessTokenValidity  app.jwt.access-token-validity (예: 30m)
     * @param refreshTokenValidity app.jwt.refresh-token-validity (예: 14d)
     */
    public JwtTokenProvider(@Value("${app.jwt.secret}") String secret,
                            @Value("${app.jwt.access-token-validity}") Duration accessTokenValidity,
                            @Value("${app.jwt.refresh-token-validity}") Duration refreshTokenValidity) {
        this.key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret));
        this.accessTokenValidity = accessTokenValidity;
        this.refreshTokenValidity = refreshTokenValidity;
    }

    /**
     * 토큰 발급.
     *
     * @param memberId  회원 ID (subject)
     * @param sid       로그인 기록 번호 (refresh_token_id)
     * @param type      TYPE_ACCESS / TYPE_REFRESH
     * @param expiresAt 만료 시각
     */
    public String issue(Long memberId, Long sid, String type, Instant expiresAt) {
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(String.valueOf(memberId))
                .claim(CLAIM_SID, String.valueOf(sid))
                .claim(CLAIM_TYPE, type)
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(expiresAt))
                .signWith(key)
                .compact();
    }

    /**
     * 서명·만료·용도(type)를 검사하고 회원 ID 와 로그인 기록 번호를 꺼낸다.
     *
     * @throws BusinessException TOKEN_EXPIRED (만료) / INVALID_TOKEN (위조·형식 오류·용도 불일치)
     */
    public TokenClaims parse(String token, String type) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .require(CLAIM_TYPE, type) // 액세스 자리에 리프레시 토큰을 넣는 것 등을 막는다
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            return new TokenClaims(Long.valueOf(claims.getSubject()), Long.valueOf(claims.get(CLAIM_SID, String.class)),
                    claims.getExpiration().toInstant());
        } catch (ExpiredJwtException e) {
            throw new BusinessException(ErrorCode.TOKEN_EXPIRED);
        } catch (JwtException | IllegalArgumentException | NullPointerException e) {
            throw new BusinessException(ErrorCode.INVALID_TOKEN);
        }
    }

    public Duration getAccessTokenValidity() {
        return accessTokenValidity;
    }

    public Duration getRefreshTokenValidity() {
        return refreshTokenValidity;
    }
}
