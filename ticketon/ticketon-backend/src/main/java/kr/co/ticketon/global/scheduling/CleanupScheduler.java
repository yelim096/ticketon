package kr.co.ticketon.global.scheduling;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import kr.co.ticketon.auth.service.VerificationService;
import kr.co.ticketon.auth.token.TokenService;
import kr.co.ticketon.member.service.MemberLifecycleService;
import lombok.RequiredArgsConstructor;

/**
 * 회원·인증 정리 작업 시간표. 서버가 여러 대여도 SchedulerLock 으로 한 대에서만 실행한다.
 * (실제 정리 로직은 각 서비스의 @Transactional 메서드에 있다)
 *
 * 서버마다 따로 돌아야 하는 메모리 정리(로그인 실패 횟수·보안문자·요청 횟수 제한)는 각 클래스의 @Scheduled 그대로 둔다.
 */
@Component
@RequiredArgsConstructor
public class CleanupScheduler {

    private static final String ZONE = "Asia/Seoul";

    private final SchedulerLock schedulerLock;
    private final VerificationService verificationService;
    private final TokenService tokenService;
    private final MemberLifecycleService memberLifecycleService;

    /** 매일 04:00 만료 후 하루 지난 인증번호 정리 */
    @Scheduled(cron = "0 0 4 * * *", zone = ZONE)
    public void deleteExpiredVerifications() {
        schedulerLock.runExclusively("verification-cleanup", verificationService::deleteExpired);
    }

    /** 매일 04:30 만료된 로그인 기록(refresh 토큰) 정리 */
    @Scheduled(cron = "0 30 4 * * *", zone = ZONE)
    public void deleteExpiredTokens() {
        schedulerLock.runExclusively("token-cleanup", tokenService::deleteExpiredTokens);
    }

    /** 매일 04:30 탈퇴 1년 지난 회원 개인정보 파기 */
    @Scheduled(cron = "0 30 4 * * *", zone = ZONE)
    public void purgeWithdrawnMembers() {
        schedulerLock.runExclusively("withdrawn-purge", memberLifecycleService::purgeWithdrawnMembers);
    }
}
