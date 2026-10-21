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

    @Modifying(flushAutomatically = true)
    @Query("delete from Verification v where v.verificationType = :type and v.verificationTarget = :target")
    int deleteAllByTypeAndTarget(@Param("type") VerificationType type, @Param("target") String target);

    @Modifying
    @Query("delete from Verification v where v.expiresAt < :threshold")
    int deleteExpiredBefore(@Param("threshold") LocalDateTime threshold);
}
