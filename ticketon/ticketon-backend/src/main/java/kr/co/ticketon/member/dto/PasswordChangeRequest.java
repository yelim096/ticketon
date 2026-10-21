package kr.co.ticketon.member.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import kr.co.ticketon.global.util.ValidationPatterns;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 비밀번호 변경 요청 (로그인 상태).
 * 현재 비밀번호와 새 비밀번호, 두 값을 한 번에 받아야 해서 member 테이블 DTO(password 필드 하나)로는
 * 표현할 수 없으므로 이것만 별도 요청 DTO 로 둔다.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PasswordChangeRequest {

    @NotBlank(message = "{validation.currentPassword.required}")
    private String currentPassword;

    @NotBlank(message = "{validation.password.required}")
    @Pattern(regexp = ValidationPatterns.PASSWORD, message = "{validation.password.pattern}")
    private String newPassword;
}
