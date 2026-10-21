package kr.co.ticketon.member.entity;

/**
 * 회원 상태. member.status 컬럼 CHECK (ACTIVE, WITHDRAWN, SUSPENDED) 와 같게 유지.
 */
public enum MemberStatus {
    /** 정상 */
    ACTIVE,
    /** 탈퇴 */
    WITHDRAWN,
    /** 정지 (관리자) */
    SUSPENDED
}
