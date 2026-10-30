package kr.co.ticketon.member.repository;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import kr.co.ticketon.member.entity.Verification;
import kr.co.ticketon.member.entity.VerificationType;
import jakarta.persistence.LockModeType;

public interface VerificationRepository extends JpaRepository<Verification, Long> {

    /** 대상의 가장 최근 인증 행 (idx_verification_target 사용) */
    Optional<Verification> findTopByVerificationTypeAndVerificationTargetOrderByIdDesc(
            VerificationType verificationType, String verificationTarget);

    /**
     * 같은 행을 잠그고 조회 (SELECT ... ORDER BY id DESC LIMIT 1 FOR UPDATE).
     * 인증번호 발송·확인·사용 처리에서 쓴다 → 같은 대상에 대한 동시 요청이 한 줄로 처리돼
     * 실패 횟수·재전송 횟수가 빠지지 않고(제한 우회 방지), 인증 1건으로 두 번 가입하지 못한다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Verification> findFirstByVerificationTypeAndVerificationTargetOrderByIdDesc(
            VerificationType verificationType, String verificationTarget);

    @Modifying(flushAutomatically = true)
    @Query("delete from Verification v where v.verificationType = :type and v.verificationTarget = :target")
    int deleteAllByTypeAndTarget(@Param("type") VerificationType type, @Param("target") String target);

    @Modifying
    @Query("delete from Verification v where v.expiresAt < :threshold")
    int deleteExpiredBefore(@Param("threshold") LocalDateTime threshold);
}
