package kr.co.ticketon.auth.token;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    /**
     * 로그인 기록 + 회원을 함께 조회 (요청마다 액세스 토큰 검증용).
     */
    @Query("select r from RefreshToken r join fetch r.member where r.id = :id")
    Optional<RefreshToken> findWithMember(@Param("id") Long id);

    /**
     * 동시성 제어: 같은 로그인 기록을 여러 요청이 동시에 바꾸지 못하도록 행에 쓰기 잠금을 건다.
     * (SELECT ... FOR UPDATE) 먼저 잠근 트랜잭션이 끝날 때까지 다른 요청은 기다리며, 트랜잭션 종료 시 자동 해제.
     * 토큰 재발급·로그아웃처럼 같은 리프레시 토큰으로 두 번 처리되면 안 되는 곳에서 쓴다.
     *
     * 잠금 대기는 최대 3초 (WAIT 3). 넘으면 MariaDB 1205 → CannotAcquireLockException → 503 REQUEST_BUSY.
     * (기본값 innodb_lock_wait_timeout 50초까지 요청 스레드·커넥션이 묶이지 않게)
     * 네이티브 SQL 로 WAIT 3 을 직접 써서 잠금 대기 시간을 SQL 에서 바로 보이게 한다.
     * (Hibernate 7.4.5 는 jakarta.persistence.lock.timeout 힌트도 WAIT 로 바꿔 준다 — 2026-12-10 SQL 로그로 확인)
     */
    @Query(value = "SELECT * FROM refresh_token WHERE refresh_token_id = :id FOR UPDATE WAIT 3", nativeQuery = true)
    Optional<RefreshToken> lock(@Param("id") Long id);

    @Query("select r from RefreshToken r where r.member.id = :memberId and r.expiresAt > :now order by r.id desc")
    List<RefreshToken> findActiveByMemberId(@Param("memberId") Long memberId, @Param("now") LocalDateTime now);

    /** 회원의 모든 로그인 기록 삭제 = 모든 기기 강제 로그아웃 */
    @Modifying(flushAutomatically = true)
    @Query("delete from RefreshToken r where r.member.id = :memberId")
    int deleteAllByMemberId(@Param("memberId") Long memberId);

    @Modifying
    @Query("delete from RefreshToken r where r.expiresAt < :now")
    int deleteExpired(@Param("now") LocalDateTime now);
}
