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
 * | nickname      | name         |                                               |
 * | phone         | phone        |                                               |
 * | zip_code      | zipCode      | 선택. 우편번호 5자리                            |
 * | address       | address      | 선택. 기본 주소 (도로명/지번)                   |
 * | address_detail| addressDetail| 선택. 상세 주소 (동·호수 등)                    |
 * | role          | role         | 응답 전용 (관리자 수정에서만 요청으로 받음)    |
 * | status        | status       | 응답 전용 (관리자 수정에서만 요청으로 받음)    |
 * | point_balance | pointBalance | 응답 전용                                      |
 * | last_login_at | lastLoginAt  | 응답 전용                                      |
 * | withdrawn_at  | withdrawnAt  | 응답 전용                                      |
 * | status_changed_at | statusChangedAt | 응답 전용. 관리자가 마지막으로 상태를 바꾼 시각 |
 * | status_changed_by | statusChangedBy | 응답 전용. 그 관리자 아이디                    |
 * | created_at    | createdAt    | 응답 전용                                      |
 * | updated_at    | updatedAt    | 응답 전용                                      |
 *
 * 요청마다 필요한 필드가 달라서 검증 그룹으로 나눈다. 컨트롤러에서 @Validated(MemberDto.Signup.class) 처럼 사용.
 *   Signup        회원가입      id, password, name + email 또는 phone (인증한 쪽 하나)
 *   Login         로그인        id, password
 *   Update        정보 수정     name, email(선택), phone(선택) — 둘 중 하나는 남아 있어야 함
 *                               zipCode·address·addressDetail(선택, 회원가입·내 정보 수정) — 셋 다 보내지 않으면 주소는 그대로, "" 이면 삭제
 *   PasswordReset 비밀번호 찾기 id, password(새 비밀번호) + email 또는 phone (인증한 쪽 하나)
 *   Withdraw      탈퇴          password(현재 비밀번호)
 *   AdminEdit     관리자 수정   role, status (이름은 관리자가 바꿀 수 없음 — 보내도 무시)
 *
 * 가입 동의 (Signup): agreeTerms·agreePrivacy·agreeAge 는 반드시 true, marketingAgreed 는 선택
 * marketingAgreed 는 정보 수정(Update)에서도 받고, 응답에서는 현재 동의 여부로 나간다.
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

    @NotBlank(groups = {Signup.class, Update.class}, message = "{validation.name.required}")
    @Size(min = 2, max = 20, groups = {Signup.class, Update.class},
            message = "{validation.name.size}")
    @Pattern(regexp = ValidationPatterns.NAME, groups = {Signup.class, Update.class},
            message = "{validation.name.pattern}")
    private String name;

    /** 선택: 문자 인증으로 가입·비밀번호 찾기할 때, 정보 수정에서 변경할 때 */
    @Pattern(regexp = ValidationPatterns.PHONE_OR_EMPTY, groups = {Signup.class, Update.class, PasswordReset.class},
            message = "{validation.phone.pattern}")
    private String phone;

    /** 선택: 우편번호 (5자리 숫자, 빈 값이면 삭제) */
    @Pattern(regexp = "^$|^\\d{5}$", groups = {Signup.class, Update.class}, message = "{validation.zipCode.pattern}")
    private String zipCode;

    /** 선택: 기본 주소 */
    @Size(max = 200, groups = {Signup.class, Update.class}, message = "{validation.address.size}")
    private String address;

    /** 선택: 상세 주소 */
    @Size(max = 100, groups = {Signup.class, Update.class}, message = "{validation.addressDetail.size}")
    private String addressDetail;

    /** 가입 동의 (요청 전용): 이용약관 · 개인정보 수집·이용 · 만 14세 이상 — 셋 다 true 여야 가입 */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private Boolean agreeTerms;

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private Boolean agreePrivacy;

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private Boolean agreeAge;

    /** 마케팅 정보 수신 동의 (선택). 요청: 가입·정보 수정 / 응답: 현재 동의 여부 */
    private Boolean marketingAgreed;

    @NotNull(groups = AdminEdit.class, message = "{validation.role.required}")
    private Role role;

    @NotNull(groups = AdminEdit.class, message = "{validation.status.required}")
    private MemberStatus status;

    private Long pointBalance;

    private LocalDateTime lastLoginAt;

    private LocalDateTime withdrawnAt;

    /** 응답 전용: 관리자가 마지막으로 상태를 바꾼 시각 · 관리자 아이디 */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private LocalDateTime statusChangedAt;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String statusChangedBy;

    /** 응답 전용: 마케팅 동의 일시 */
    private LocalDateTime marketingAgreedAt;

    /** 응답 전용: 필수 동의 이력 (관리자 회원 상세에 표시). 이 기능 이전 가입자는 null */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private LocalDateTime termsAgreedAt;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private LocalDateTime privacyAgreedAt;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private LocalDateTime ageConfirmedAt;

    /**
     * 응답 전용: 탈퇴 회원의 개인정보가 파기되었는지 (탈퇴 1년 후 또는 즉시 파기 요청 처리)
     * 요청 본문에는 없는 값이라 기본형(boolean) 대신 Boolean 으로 둔다 — Jackson 3 은 기본형 칸이 비면 요청을 거절한다.
     */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Boolean personalInfoPurged;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /** 엔티티 → 응답 DTO (비밀번호 제외) */
    public static MemberDto from(Member member) {
        return MemberDto.builder()
                .memberId(member.getId())
                .id(member.getLoginId())
                .email(member.getEmail())
                .name(member.getName())
                .phone(member.getPhone())
                .zipCode(member.getZipCode())
                .address(member.getAddress())
                .addressDetail(member.getAddressDetail())
                .role(member.getRole())
                .status(member.getStatus())
                .pointBalance(member.getPointBalance())
                .lastLoginAt(member.getLastLoginAt())
                .withdrawnAt(member.getWithdrawnAt())
                .statusChangedAt(member.getStatusChangedAt())
                .statusChangedBy(member.getStatusChangedBy())
                .personalInfoPurged(member.isPersonalInfoPurged())
                .marketingAgreedAt(member.getMarketingAgreedAt())
                .marketingAgreed(member.getMarketingAgreedAt() != null)
                .termsAgreedAt(member.getTermsAgreedAt())
                .privacyAgreedAt(member.getPrivacyAgreedAt())
                .ageConfirmedAt(member.getAgeConfirmedAt())
                .createdAt(member.getCreatedAt())
                .updatedAt(member.getUpdatedAt())
                .build();
    }
}
