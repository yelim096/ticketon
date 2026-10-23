package kr.co.ticketon.member.entity;

import java.time.LocalDateTime;

import org.hibernate.annotations.CreationTimestamp;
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
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 회원 (member 테이블).
 *
 * enum 컬럼에 @JdbcTypeCode(VARCHAR) 를 붙이는 이유: Hibernate 는 MariaDB 에서 enum 을
 * 기본적으로 ENUM 타입으로 다루는데, 우리 테이블은 VARCHAR + CHECK 이므로 VARCHAR 로 맞춘다.
 */
@Entity
@Table(name = "member")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Member {

    private static final String WITHDRAWN_NICKNAME = "탈퇴회원";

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
    private String nickname;

    @Column(name = "phone", length = 20)
    private String phone;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "role", nullable = false, length = 20)
    private Role role;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 20)
    private MemberStatus status;

    @Column(name = "point_balance", nullable = false)
    private Long pointBalance;

    @Column(name = "last_login_at")
    private LocalDateTime lastLoginAt;

    @Column(name = "withdrawn_at")
    private LocalDateTime withdrawnAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    private Member(String loginId, String email, String encodedPassword, String nickname, String phone) {
        this.loginId = loginId;
        this.email = email;
        this.password = encodedPassword;
        this.nickname = nickname;
        this.phone = phone;
        this.role = Role.USER;
        this.status = MemberStatus.ACTIVE;
        this.pointBalance = 0L;
    }

    /**
     * 일반 회원 생성. loginId·email 은 정규화(소문자), password 는 암호화된 값.
     * email·phone 은 인증한 것만 넣는다 (둘 중 하나는 있어야 함, 관리자는 둘 다 없어도 됨)
     */
    public static Member create(String loginId, String email, String encodedPassword, String nickname, String phone) {
        return new Member(loginId, email, encodedPassword, nickname, phone);
    }

    public boolean isActive() {
        return status == MemberStatus.ACTIVE;
    }

    public boolean isSuspended() {
        return status == MemberStatus.SUSPENDED;
    }

    public boolean isWithdrawn() {
        return status == MemberStatus.WITHDRAWN;
    }

    public void recordLogin(LocalDateTime loginAt) {
        this.lastLoginAt = loginAt;
    }

    /** 포인트 적립 (회원가입 축하 포인트 등). 0 이하 금액은 무시한다. */
    public void earnPoint(long amount) {
        if (amount > 0) {
            this.pointBalance += amount;
        }
    }

    /** 회원정보 수정: 닉네임·이메일·휴대폰 (이메일·휴대폰은 인증을 마친 값 또는 null) */
    public void changeProfile(String nickname, String email, String phone) {
        this.nickname = nickname;
        this.email = email;
        this.phone = phone;
    }

    /** 관리자 수정: 닉네임·권한·상태 (정지 = SUSPENDED) */
    public void changeByAdmin(String nickname, Role role, MemberStatus status) {
        this.nickname = nickname;
        this.role = role;
        this.status = status;
    }

    public void changePassword(String encodedPassword) {
        this.password = encodedPassword;
    }

    /**
     * 탈퇴 처리 (소프트 삭제).
     * 개인정보(이메일·닉네임·전화번호)를 지워 같은 이메일로 다시 가입할 수 있게 한다.
     * 아이디는 남겨 두어 다른 사람이 같은 아이디로 가입하지 못하게 한다.
     */
    public void withdraw(LocalDateTime withdrawnAt) {
        this.email = null;
        this.nickname = WITHDRAWN_NICKNAME;
        this.phone = null;
        this.status = MemberStatus.WITHDRAWN;
        this.withdrawnAt = withdrawnAt;
    }


}
