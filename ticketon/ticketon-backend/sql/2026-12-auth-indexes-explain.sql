-- =====================================================================
-- P2-1 인덱스 적용 전·후 비교용 EXPLAIN (읽기 전용, 데이터 변경 없음)
-- 2026-12-auth-indexes.sql 실행 전에 한 번, 실행 후에 한 번 돌려 type / key / rows 를 비교한다.
-- 값('01012345678' 등)은 실제 데이터에 맞게 바꿔도 된다.
-- =====================================================================

-- 1) MemberRepository.findAllByPhone
EXPLAIN SELECT * FROM member WHERE phone = '01012345678';

-- 1-1) MemberRepository.existsByPhoneAndStatus
EXPLAIN SELECT member_id FROM member WHERE phone = '01012345678' AND status = 'ACTIVE' LIMIT 1;

-- 2) RefreshTokenRepository.deleteExpired (DELETE 대신 같은 조건의 SELECT 로 확인)
EXPLAIN SELECT refresh_token_id FROM refresh_token WHERE expires_at < NOW(3);

-- 3) MemberLifecycleService.purgeWithdrawnMembers 대상 조회 (1,000건씩)
EXPLAIN SELECT member_id FROM member
WHERE status = 'WITHDRAWN'
  AND withdrawn_at < NOW(3) - INTERVAL 365 DAY
  AND password <> '{purged}'
ORDER BY member_id
LIMIT 1000;
