package kr.co.ticketon.member.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import kr.co.ticketon.member.entity.Member;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 탈퇴 회원 개인정보 파기 (매일 04:30, 서울 시간)
 *
 * 탈퇴 정책: 탈퇴해도 회원정보는 app.member.withdrawn-retention-days(기본 365일 = 1년) 동안 그대로 보관한다.
 *   (분쟁·환불 문의 대응, 부정 이용 방지 — 회원가입 개인정보 동의와 탈퇴 안내 문구에 고지)
 * 보관 기간이 지나면 개인을 알아볼 수 있는 정보를 지운다 (소프트 삭제: 행은 남기고 값만 파기)
 *   - 이메일·휴대폰·주소·이름·비밀번호 해시·마지막 로그인·마케팅 동의 → 삭제(이름은 "탈퇴회원")
 *   - 선호 장르 삭제
 *   - 아이디는 같은 아이디 재가입을 막기 위해 남긴다
 *   - 예매·결제 기록은 전자상거래법상 보관 의무(대금 결제 5년 등)가 있어 지우지 않는다
 * 회원이 즉시 파기를 요청하면 관리자가 회원 상세에서 바로 파기한다 (MemberService.purgeWithdrawnByAdmin, 같은 처리).
 *
 * 대상을 BATCH_SIZE(1,000)건씩 나눠, 묶음마다 별도 트랜잭션으로 커밋한다.
 * → 대상이 많아도 트랜잭션이 길어지거나 잠금이 넓게 잡히지 않는다. 중간에 실패해도 앞 묶음은 이미 파기된 상태로 남는다.
 * 이미 파기된 회원은 조건(password <> PURGED_PASSWORD)에서 빠지므로 여러 번 돌아도 안전하다.
 */
@Slf4j
@Service
public class MemberLifecycleService {

    /** 한 트랜잭션에서 파기할 최대 회원 수 */
    static final int BATCH_SIZE = 1000;

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;

    @Value("${app.member.withdrawn-retention-days:365}")
    private int withdrawnRetentionDays;

    public MemberLifecycleService(JdbcTemplate jdbcTemplate, PlatformTransactionManager transactionManager) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /** 한 묶음의 결과: 고른 대상 수, 실제 파기한 수 */
    private record BatchResult(int selected, int purged) {
    }

    /**
     * 매일 04:30 CleanupScheduler 가 서버 한 대에서만 부른다.
     * 이 메서드에는 @Transactional 을 붙이지 않는다 (붙이면 모든 묶음이 한 트랜잭션으로 합쳐진다).
     *
     * @return 이번에 파기한 총 회원 수
     */
    public int purgeWithdrawnMembers() {
        int total = 0;
        int batches = 0;
        while (true) {
            BatchResult result = transactionTemplate.execute(status -> purgeBatch());
            if (result == null || result.selected() == 0) {
                break;
            }
            batches++;
            total += result.purged();
            // 덜 찼으면 남은 대상이 없다 (마지막 빈 조회 한 번을 아낀다)
            // 고른 대상을 하나도 파기하지 못했으면(다른 요청이 먼저 처리 등) 같은 대상을 다시 고르지 않게 멈춘다
            if (result.selected() < BATCH_SIZE || result.purged() == 0) {
                break;
            }
        }
        if (total > 0) {
            log.info("탈퇴 회원 개인정보 파기 {}건, {}번에 나눠 처리 (탈퇴 후 {}일 경과)", total, batches, withdrawnRetentionDays);
        }
        return total;
    }

    /** 대상 member_id 를 BATCH_SIZE 건 고르고, 그 회원들의 선호 장르 삭제 → 개인정보 파기 (한 트랜잭션) */
    private BatchResult purgeBatch() {
        List<Long> memberIds = jdbcTemplate.queryForList("""
                SELECT member_id FROM member
                WHERE status = 'WITHDRAWN'
                  AND withdrawn_at < NOW(3) - INTERVAL ? DAY
                  AND password <> ?
                ORDER BY member_id
                LIMIT ?
                """, Long.class, withdrawnRetentionDays, Member.PURGED_PASSWORD, BATCH_SIZE);
        if (memberIds.isEmpty()) {
            return new BatchResult(0, 0);
        }
        String in = String.join(",", Collections.nCopies(memberIds.size(), "?"));

        // 선호 장르 먼저 (아래 UPDATE 후에는 비밀번호 조건으로 대상을 고를 수 없으므로)
        jdbcTemplate.update("DELETE FROM member_preference WHERE member_id IN (" + in + ")", memberIds.toArray());

        // 고른 뒤 상태가 바뀐 회원은 건너뛰도록 조건을 한 번 더 건다
        List<Object> args = new ArrayList<>();
        args.add(Member.PURGED_PASSWORD);
        args.add(Member.WITHDRAWN_NAME);
        args.addAll(memberIds);
        args.add(withdrawnRetentionDays);
        args.add(Member.PURGED_PASSWORD);
        int purged = jdbcTemplate.update("""
                UPDATE member
                SET password = ?, nickname = ?, last_login_at = NULL,
                    email = NULL, phone = NULL, zip_code = NULL, address = NULL, address_detail = NULL,
                    marketing_agreed_at = NULL, updated_at = NOW(3)
                WHERE member_id IN (%s)
                  AND status = 'WITHDRAWN'
                  AND withdrawn_at < NOW(3) - INTERVAL ? DAY
                  AND password <> ?
                """.formatted(in), args.toArray());
        log.debug("탈퇴 회원 개인정보 파기 묶음: 대상 {}건, 파기 {}건", memberIds.size(), purged);
        return new BatchResult(memberIds.size(), purged);
    }
}
