package kr.co.ticketon.member.repository;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import kr.co.ticketon.member.entity.Verification;
import kr.co.ticketon.member.entity.VerificationType;

public interface VerificationRepository extends JpaRepository<Verification, Long> {

    /** 대상의 가장 최근 인증 행 (idx_verification_target 사용) */
    Optional<Verification> findTopByVerificationTypeAndVerificationTargetOrderByIdDesc(
            VerificationType verificationType, String verificationTarget);

    /**
     * 같은 행을 잠그고 조회 (SELECT ... ORDER BY id DESC LIMIT 1 FOR UPDATE).
     * 인증번호 발송·확인·사용 처리에서 쓴다 → 같은 대상에 대한 동시 요청이 한 줄로 처리돼
     * 실패 횟수·재전송 횟수가 빠지지 않고(제한 우회 방지), 인증 1건으로 두 번 가입하지 못한다.
     *
     * 잠금 대기는 최대 3초 (WAIT 3, lockLatest 참고). 이름은 예전 파생 쿼리 이름을 그대로 두어 호출부를 바꾸지 않았다.
     */
    default Optional<Verification> findFirstByVerificationTypeAndVerificationTargetOrderByIdDesc(
            VerificationType verificationType, String verificationTarget) {
        return lockLatest(verificationType.name(), verificationTarget);
    }

    /**
     * 대상의 가장 최근 인증 행을 잠금 대기 최대 3초로 잠그고 조회.
     * 넘으면 MariaDB 1205 → CannotAcquireLockException → 503 REQUEST_BUSY.
     * 네이티브 SQL 로 WAIT 3 을 직접 써서 잠금 대기 시간을 SQL 에서 바로 보이게 한다.
     * (Hibernate 7.4.5 는 jakarta.persistence.lock.timeout 힌트도 WAIT 로 바꿔 준다 — 2026-12-10 SQL 로그로 확인)
     */
    @Query(value = """
            SELECT * FROM verification
            WHERE verification_type = :type AND verification_target = :target
            ORDER BY verification_id DESC
            LIMIT 1
            FOR UPDATE WAIT 3
            """, nativeQuery = true)
    Optional<Verification> lockLatest(@Param("type") String verificationType, @Param("target") String verificationTarget);

    @Modifying(flushAutomatically = true)
    @Query("delete from Verification v where v.verificationType = :type and v.verificationTarget = :target")
    int deleteAllByTypeAndTarget(@Param("type") VerificationType type, @Param("target") String target);

    @Modifying
    @Query("delete from Verification v where v.expiresAt < :threshold")
    int deleteExpiredBefore(@Param("threshold") LocalDateTime threshold);
}
