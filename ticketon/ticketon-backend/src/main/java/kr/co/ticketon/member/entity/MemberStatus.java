package kr.co.ticketon.member.entity;

/**
 * 회원 상태. member.status 컬럼 CHECK (ACTIVE, WITHDRAWN, SUSPENDED, DORMANT) 와 같게 유지.
 */
public enum MemberStatus {
    /** 정상 */
    ACTIVE,
    /** 탈퇴 */
    WITHDRAWN,
    /** 정지 (관리자) */
    SUSPENDED,
    /** 휴면: 오래 로그인하지 않은 회원 (MemberLifecycleService). 본인 인증 후 해제하면 다시 ACTIVE */
    DORMANT
}
