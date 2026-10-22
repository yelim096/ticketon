package kr.co.ticketon.member.dto;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import kr.co.ticketon.global.util.ValidationPatterns;
import kr.co.ticketon.member.entity.Member;
import kr.co.ticketon.member.entity.MemberStatus;
import kr.co.ticketon.member.entity.Role;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * member 테이블 DTO. 필드는 테이블 컬럼과 1:1 (snake_case 컬럼 → camelCase 필드).
 *
 * | 컬럼          | 필드         | 비고                                          |
 * |---------------|--------------|-----------------------------------------------|
 * | member_id     | memberId     | 회원 고유 번호                                 |
 * | id            | id           | 로그인 아이디                                  |
 * | email         | email        | 이메일 인증으로 가입한 경우만                   |
 * | password      | password     | 요청으로만 받고 응답 JSON 에는 절대 나가지 않음 |
 * | nickname      | nickname     |                                               |
 * | phone         | phone        |                                               |
 * | role          | role         | 응답 전용 (관리자 수정에서만 요청으로 받음)    |
 * | status        | status       | 응답 전용 (관리자 수정에서만 요청으로 받음)    |
 * | point_balance | pointBalance | 응답 전용                                      |
 * | last_login_at | lastLoginAt  | 응답 전용                                      |
 * | withdrawn_at  | withdrawnAt  | 응답 전용                                      |
 * | created_at    | createdAt    | 응답 전용                                      |
 * | updated_at    | updatedAt    | 응답 전용                                      |
 *
 * 요청마다 필요한 필드가 달라서 검증 그룹으로 나눈다. 컨트롤러에서 @Validated(MemberDto.Signup.class) 처럼 사용.
 *   Signup        회원가입      id, password, nickname + email 또는 phone (인증한 쪽 하나)
 *   Login         로그인        id, password
 *   Update        정보 수정     nickname, email(선택), phone(선택) — 둘 중 하나는 남아 있어야 함
 *   PasswordReset 비밀번호 찾기 id, password(새 비밀번호) + email 또는 phone (인증한 쪽 하나)
 *   Withdraw      탈퇴          password(현재 비밀번호)
 *   AdminEdit     관리자 수정   nickname, role, status
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MemberDto {

    /** 검증 그룹 */
    public interface Signup {
    }

    public interface Login {
    }

    public interface Update {
    }

    public interface PasswordReset {
    }

    public interface Withdraw {
    }

    public interface AdminEdit {
    }

    private Long memberId;

    /** 로그인 아이디 (id 컬럼) */
    @NotBlank(groups = {Signup.class, Login.class, PasswordReset.class}, message = "{validation.id.required}")
    @Pattern(regexp = ValidationPatterns.LOGIN_ID, groups = Signup.class, message = "{validation.id.pattern}")
    private String id;

    /** 선택: 이메일 인증으로 가입·비밀번호 찾기·회원정보 수정에서 등록/변경할 때 */
    @Email(groups = {Signup.class, PasswordReset.class, Update.class}, message = "{validation.email.invalid}")
    @Size(max = 100, groups = {Signup.class, Update.class}, message = "{validation.email.size}")
    private String email;

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @NotBlank(groups = {Signup.class, Login.class, PasswordReset.class, Withdraw.class},
            message = "{validation.password.required}")
    @Pattern(regexp = ValidationPatterns.PASSWORD, groups = {Signup.class, PasswordReset.class},
            message = "{validation.password.pattern}")
    private String password;

    @NotBlank(groups = {Signup.class, Update.class, AdminEdit.class}, message = "{validation.nickname.required}")
    @Size(min = 2, max = 20, groups = {Signup.class, Update.class, AdminEdit.class},
            message = "{validation.nickname.size}")
    private String nickname;

    /** 선택: 문자 인증으로 가입·비밀번호 찾기할 때, 정보 수정에서 변경할 때 */
    @Pattern(regexp = ValidationPatterns.PHONE_OR_EMPTY, groups = {Signup.class, Update.class, PasswordReset.class},
            message = "{validation.phone.pattern}")
    private String phone;

    @NotNull(groups = AdminEdit.class, message = "{validation.role.required}")
    private Role role;

    @NotNull(groups = AdminEdit.class, message = "{validation.status.required}")
    private MemberStatus status;

    private Long pointBalance;

    private LocalDateTime lastLoginAt;

    private LocalDateTime withdrawnAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /** 엔티티 → 응답 DTO (비밀번호 제외) */
    public static MemberDto from(Member member) {
        return MemberDto.builder()
                .memberId(member.getId())
                .id(member.getLoginId())
                .email(member.getEmail())
                .nickname(member.getNickname())
                .phone(member.getPhone())
                .role(member.getRole())
                .status(member.getStatus())
                .pointBalance(member.getPointBalance())
                .lastLoginAt(member.getLastLoginAt())
                .withdrawnAt(member.getWithdrawnAt())
                .createdAt(member.getCreatedAt())
                .updatedAt(member.getUpdatedAt())
                .build();
    }
}
