package kr.co.ticketon.member.entity;

/**
 * 인증 종류. verification.verification_type 컬럼 CHECK (EMAIL, SMS) 와 같게 유지.
 */
public enum VerificationType {
    EMAIL,
    SMS
}
