package kr.co.ticketon.global.security;

import kr.co.ticketon.member.entity.Role;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.Getter;

/**
 * 인증된 회원 정보. 액세스 토큰에서 꺼내 SecurityContext 에 담는다.
 *
 * <pre>
 * 컨트롤러에서 사용:
 * public ApiResponse<...> myApi(@AuthenticationPrincipal MemberPrincipal principal) {
 *     Long memberId = principal.getMemberId();
 * }
 * </pre>
 */
@Getter
@AllArgsConstructor
@Data
public class MemberPrincipal {

    private final Long memberId;
    private final Role role;

    /** Spring Security 권한 이름 (ROLE_USER / ROLE_ADMIN) */
    public String getAuthority() {
        return "ROLE_" + role.name();
    }
}
