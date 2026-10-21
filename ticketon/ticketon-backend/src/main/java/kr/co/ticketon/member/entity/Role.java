package kr.co.ticketon.member.entity;

/**
 * 회원 권한. member.role 컬럼 CHECK (USER, ADMIN) 과 같게 유지.
 */
public enum Role {
    USER,
    ADMIN
}
