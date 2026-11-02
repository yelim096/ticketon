package kr.co.ticketon.member.entity;

/**
 * 회원 상태. member.status 컬럼 CHECK (ACTIVE, WITHDRAWN, SUSPENDED) 와 같게 유지.
 */
public enum MemberStatus {
    /** 정상 */
    ACTIVE,
    /** 탈퇴 (탈퇴 후 1년간 정보 보관, 이후 개인정보 파기 — MemberLifecycleService) */
    WITHDRAWN,
    /** 정지 (관리자) */
    SUSPENDED
}
