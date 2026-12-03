-- =====================================================================
-- ticketOn 회원·인증 인덱스 추가·정리 (2026-12, 요청서 P2-1)
-- 대상: MariaDB 10.11 / ticketon 스키마
-- 여러 번 실행해도 안전하다 (IF NOT EXISTS / IF EXISTS).
--
-- 실행 전 확인 (결과를 보고 이미 같은 컬럼 인덱스가 다른 이름으로 있으면 해당 줄은 건너뛴다):
--   SHOW INDEX FROM member;
--   SHOW INDEX FROM refresh_token;
--   SHOW INDEX FROM verification;
-- IF NOT EXISTS 는 '이름'만 비교한다. 같은 컬럼에 다른 이름의 인덱스가 있으면 중복으로 하나 더 생긴다.
-- =====================================================================

-- 1) 휴대폰 번호로 회원 찾기 (MemberRepository.findAllByPhone / existsByPhoneAndStatus)
--    인증번호 발송·가입마다 member 전체 스캔하던 것을 막는다.
--    탈퇴 회원 번호를 1년 보관하므로 UNIQUE 는 걸 수 없다.
CREATE INDEX IF NOT EXISTS idx_member_phone ON member (phone);

-- 2) 만료된 로그인 기록 정리 (RefreshTokenRepository.deleteExpired: expires_at < now, 매일 04:30)
CREATE INDEX IF NOT EXISTS idx_refresh_token_expires ON refresh_token (expires_at);

-- 3) 탈퇴 회원 개인정보 파기 대상 찾기 (MemberLifecycleService.purgeWithdrawnMembers)
--    등호 조건(status)을 앞, 범위 조건(withdrawn_at)을 뒤에 둔다.
CREATE INDEX IF NOT EXISTS idx_member_status_withdrawn ON member (status, withdrawn_at);

-- 4) login_id·email 중복 UNIQUE 정리 — SHOW INDEX 결과를 본 뒤에 주석을 풀고 실행한다.
--    같은 컬럼에 UNIQUE 인덱스가 두 개씩 있으면 쓰기마다 인덱스를 두 번 갱신한다.
--    남길 쪽: 아래 이름 중 '실제로 존재하는 것 하나'. 지울 쪽: 같은 컬럼의 나머지 UNIQUE.
--    (ddl-auto=none 이라 엔티티의 unique = true 는 DB 에 아무것도 만들지 않는다 — 이름은 DB 실제 값 기준으로 정한다)
--    login_id 를 지우면 UNIQUE 가 사라지므로, 반드시 같은 컬럼의 UNIQUE 가 하나 남는지 확인한 뒤 실행한다.
-- DROP INDEX IF EXISTS uq_membr_login_id ON member;
-- DROP INDEX IF EXISTS uq_member_email ON member;
