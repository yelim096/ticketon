package kr.co.ticketon.member.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.co.ticketon.member.entity.Member;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 탈퇴 회원 개인정보 파기 (매일 04:30, 서울 시간)
 *
 * 탈퇴 정책: 탈퇴해도 회원정보는 app.member.withdrawn-retention-days(기본 365일 = 1년) 동안 그대로 보관한다.
 *   (분쟁·환불 문의 대응, 부정 이용 방지 — 회원가입 개인정보 동의와 탈퇴 안내 문구에 고지)
 * 보관 기간이 지나면 개인을 알아볼 수 있는 정보를 지운다 (소프트 삭제: 행은 남기고 값만 파기)
 *   - 이메일·휴대폰·주소·닉네임·비밀번호 해시·마지막 로그인·마케팅 동의 → 삭제(닉네임은 "탈퇴회원")
 *   - 선호 장르 삭제
 *   - 아이디는 같은 아이디 재가입을 막기 위해 남긴다
 *   - 예매·결제 기록은 전자상거래법상 보관 의무(대금 결제 5년 등)가 있어 지우지 않는다
 * 회원이 즉시 파기를 요청하면 관리자가 회원 상세에서 바로 파기한다 (MemberService.purgeWithdrawnByAdmin, 같은 처리).
 *
 * 한 번의 UPDATE 로 처리하고, 이미 파기된 회원은 조건에서 빠지므로 여러 번 돌아도 안전하다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MemberLifecycleService {

    private final JdbcTemplate jdbcTemplate;

    @Value("${app.member.withdrawn-retention-days:365}")
    private int withdrawnRetentionDays;

    @Scheduled(cron = "0 30 4 * * *", zone = "Asia/Seoul")
    @Transactional
    public int purgeWithdrawnMembers() {
        // 선호 장르 먼저 (아래 UPDATE 후에는 비밀번호 조건으로 대상을 고를 수 없으므로)
        jdbcTemplate.update("""
                DELETE mp FROM member_preference mp
                JOIN member m ON m.member_id = mp.member_id
                WHERE m.status = 'WITHDRAWN'
                  AND m.withdrawn_at < NOW(3) - INTERVAL ? DAY
                  AND m.password <> ?
                """, withdrawnRetentionDays, Member.PURGED_PASSWORD);
        int purged = jdbcTemplate.update("""
                UPDATE member
                SET password = ?, nickname = ?, last_login_at = NULL,
                    email = NULL, phone = NULL, zip_code = NULL, address = NULL, address_detail = NULL,
                    marketing_agreed_at = NULL, updated_at = NOW(3)
                WHERE status = 'WITHDRAWN'
                  AND withdrawn_at < NOW(3) - INTERVAL ? DAY
                  AND password <> ?
                """, Member.PURGED_PASSWORD, Member.WITHDRAWN_NICKNAME, withdrawnRetentionDays, Member.PURGED_PASSWORD);
        if (purged > 0) {
            log.info("탈퇴 회원 개인정보 파기 {}건 (탈퇴 후 {}일 경과)", purged, withdrawnRetentionDays);
        }
        return purged;
    }
}
