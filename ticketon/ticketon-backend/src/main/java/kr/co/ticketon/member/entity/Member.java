package kr.co.ticketon.member.entity;

import java.time.LocalDateTime;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 회원 (member 테이블).
 *
 * enum 컬럼에 @JdbcTypeCode(VARCHAR) 를 붙이는 이유: Hibernate 는 MariaDB 에서 enum 을
 * 기본적으로 ENUM 타입으로 다루는데, 우리 테이블은 VARCHAR + CHECK 이므로 VARCHAR 로 맞춘다.
 *
 * @DynamicUpdate: 바뀐 컬럼만 UPDATE 한다.
 *   기본 동작은 모든 컬럼을 다시 쓰므로, 로그인(last_login_at)·회원정보 수정 중에 결제·환불·관리자 지급이
 *   point_balance 를 바꾸면, 먼저 읽어 둔 옛 잔액으로 덮어써 포인트가 사라지거나 되살아난다(lost update).
 *   포인트 잔액은 엔티티로 바꾸지 않고 MemberPointService 의 원자적 UPDATE(잔액 = 잔액 ± 금액)로만 바꾼다.
 */
@DynamicUpdate
@Entity
// indexes 는 문서화용 (ddl-auto=none 이라 DB 에 적용되지 않음). 실제 생성: sql/2026-12-auth-indexes.sql
@Table(name = "member", indexes = {
        @Index(name = "idx_member_phone", columnList = "phone"),
        @Index(name = "idx_member_status_withdrawn", columnList = "status, withdrawn_at")
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Member {

    /** 개인정보를 파기한 탈퇴 회원의 이름 */
    public static final String WITHDRAWN_NAME = "탈퇴회원";

    /** 개인정보를 파기한 탈퇴 회원의 비밀번호 칸 값. BCrypt 형식이 아니라 어떤 비밀번호와도 일치하지 않는다 */
    public static final String PURGED_PASSWORD = "{purged}";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "member_id")
    private Long id;

    /** 로그인 아이디 (id 컬럼). 회원 고유 번호(member_id)는 위의 id 필드 */
    @Column(name = "login_id", nullable = false, unique = true, length = 20)
    private String loginId;

    /** 이메일 인증으로 가입한 경우만 있음 */
    @Column(name = "email", unique = true, length = 255)
    private String email;

    @Column(name = "password", nullable = false, length = 255)
    private String password;

    @Column(name = "nickname", nullable = false, length = 50)
    private String name;

    @Column(name = "phone", length = 20)
    private String phone;

    /** 주소 (선택). 우편번호 5자리 · 기본 주소(도로명/지번) · 상세 주소 */
    @Column(name = "zip_code", length = 10)
    private String zipCode;

    @Column(name = "address", length = 200)
    private String address;

    @Column(name = "address_detail", length = 100)
    private String addressDetail;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "role", nullable = false, length = 20)
    private Role role;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 20)
    private MemberStatus status;

    /** 포인트 잔액. 가입 후에는 MemberPointService(원자적 UPDATE + point_history)로만 바꾼다 */
    @Column(name = "point_balance", nullable = false)
    private Long pointBalance;

    @Column(name = "last_login_at")
    private LocalDateTime lastLoginAt;

    @Column(name = "withdrawn_at")
    private LocalDateTime withdrawnAt;

    /** 관리자가 마지막으로 상태(정상·정지·탈퇴)를 바꾼 시각 · 그 관리자 아이디 (관리자 회원 상세에 표시) */
    @Column(name = "status_changed_at")
    private LocalDateTime statusChangedAt;

    @Column(name = "status_changed_by", length = 50)
    private String statusChangedBy;

    /**
     * 필수 동의 이력 (가입할 때 한 번 기록, 이후 바뀌지 않음). 누가 언제 필수 동의를 했는지 확인하는 근거.
     * 동의 기록은 개인정보가 아니므로 탈퇴·개인정보 파기 후에도 남긴다. 이 기능 이전 가입자는 null.
     */
    @Column(name = "terms_agreed_at")
    private LocalDateTime termsAgreedAt;        // 이용약관 동의 일시

    @Column(name = "privacy_agreed_at")
    private LocalDateTime privacyAgreedAt;      // 개인정보 수집·이용 동의 일시

    @Column(name = "age_confirmed_at")
    private LocalDateTime ageConfirmedAt;       // 만 14세 이상 확인 일시

    /** 마케팅 정보 수신 동의 일시 (선택, null = 미동의) */
    @Column(name = "marketing_agreed_at")
    private LocalDateTime marketingAgreedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    private Member(String loginId, String email, String encodedPassword, String name, String phone) {
        this.loginId = loginId;
        this.email = email;
        this.password = encodedPassword;
        this.name = name;
        this.phone = phone;
        this.role = Role.USER;
        this.status = MemberStatus.ACTIVE;
        this.pointBalance = 0L;
    }

    /**
     * 일반 회원 생성. loginId·email 은 정규화(소문자), password 는 암호화된 값.
     * email·phone 은 인증한 것만 넣는다 (둘 중 하나는 있어야 함, 관리자는 둘 다 없어도 됨)
     */
    public static Member create(String loginId, String email, String encodedPassword, String name, String phone) {
        return new Member(loginId, email, encodedPassword, name, phone);
    }

    public boolean isActive() {
        return status == MemberStatus.ACTIVE;
    }

    public boolean isSuspended() {
        return status == MemberStatus.SUSPENDED;
    }

    /** 가입할 때 동의 기록: 필수 3개(이용약관·개인정보·만 14세), 선택한 경우 마케팅 (필수 동의 여부는 AuthService 에서 확인) */
    public void agreeOnSignup(LocalDateTime agreedAt, boolean marketing) {
        this.termsAgreedAt = agreedAt;
        this.privacyAgreedAt = agreedAt;
        this.ageConfirmedAt = agreedAt;
        this.marketingAgreedAt = marketing ? agreedAt : null;
    }

    /** 마케팅 정보 수신 동의 변경 (회원정보 수정). 이미 같은 상태면 동의 일시를 바꾸지 않는다 */
    public void changeMarketingConsent(boolean agree, LocalDateTime now) {
        if (agree && this.marketingAgreedAt == null) {
            this.marketingAgreedAt = now;
        } else if (!agree) {
            this.marketingAgreedAt = null;
        }
    }

    public boolean isWithdrawn() {
        return status == MemberStatus.WITHDRAWN;
    }

    public void recordLogin(LocalDateTime loginAt) {
        this.lastLoginAt = loginAt;
    }

    /**
     * 포인트 적립 — 저장 전(가입할 때) 초기 잔액을 정하는 용도로만 쓴다.
     * 이미 저장된 회원의 잔액을 이 메서드로 바꾸면 동시 변경을 덮어쓸 수 있으므로 MemberPointService 를 쓴다.
     * 0 이하 금액은 무시한다.
     */
    public void earnPoint(long amount) {
        if (amount > 0) {
            this.pointBalance += amount;
        }
    }

    /** 회원정보 수정: 이름·이메일·휴대폰 (이메일·휴대폰은 인증을 마친 값 또는 null) */
    public void changeProfile(String name, String email, String phone) {
        this.name = name;
        this.email = email;
        this.phone = phone;
    }

    /** 주소 변경. 모두 null 이면 주소 삭제 (값 정리·검증은 MemberService 에서) */
    public void changeAddress(String zipCode, String address, String addressDetail) {
        this.zipCode = zipCode;
        this.address = address;
        this.addressDetail = addressDetail;
    }

    /** 관리자 수정: 권한·상태 (정지 = SUSPENDED). 이름은 회원 본인만 바꿀 수 있다 */
    public void changeByAdmin(Role role, MemberStatus status) {
        this.role = role;
        this.status = status;
    }

    public void changePassword(String encodedPassword) {
        this.password = encodedPassword;
    }

    /**
     * 탈퇴 처리. 상태만 WITHDRAWN 으로 바꾸고 회원정보는 1년간 그대로 보관한다.
     * (분쟁·환불 문의 대응, 부정 이용 방지 — 회원가입 개인정보 동의·탈퇴 안내에 고지)
     * - 로그인·비밀번호 찾기는 막힌다 (정상 회원만 허용)
     * - 마케팅 정보 수신 동의는 바로 철회한다
     * - 1년이 지나면 MemberLifecycleService 가 개인정보를 파기한다(purgePersonalInfo 와 같은 처리)
     * - 회원이 즉시 파기를 요청하면 관리자가 회원 상세에서 바로 파기할 수 있다
     */
    /** 관리자가 상태를 바꿨을 때 누가·언제 바꿨는지 남긴다 */
    public void recordStatusChange(String adminLoginId, LocalDateTime changedAt) {
        this.statusChangedBy = adminLoginId;
        this.statusChangedAt = changedAt;
    }

    public void withdraw(LocalDateTime withdrawnAt) {
        this.marketingAgreedAt = null;
        this.status = MemberStatus.WITHDRAWN;
        this.withdrawnAt = withdrawnAt;
    }

    /**
     * 탈퇴 회원 개인정보 파기 (소프트 삭제). 행은 남기고 개인을 알아볼 수 있는 값만 지운다.
     * - 아이디는 남겨 같은 아이디로 다른 사람이 가입하지 못하게 한다
     * - 예매·결제 기록은 전자상거래법상 보관 의무가 있어 그대로 둔다
     */
    public void purgePersonalInfo() {
        this.email = null;
        this.name = WITHDRAWN_NAME;
        this.phone = null;
        this.zipCode = null;
        this.address = null;
        this.addressDetail = null;
        this.password = PURGED_PASSWORD;
        this.lastLoginAt = null;
        this.marketingAgreedAt = null;
    }

    /** 탈퇴 후 개인정보까지 파기된 회원인지 */
    public boolean isPersonalInfoPurged() {
        return isWithdrawn() && PURGED_PASSWORD.equals(password);
    }


}