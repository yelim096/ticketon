package kr.co.ticketon.member.preference;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import kr.co.ticketon.global.response.ApiResponse;
import kr.co.ticketon.global.security.MemberPrincipal;
import kr.co.ticketon.member.dto.MemberPreferenceDto;
import lombok.RequiredArgsConstructor;

/**
 * 내 선호 장르 API (로그인 필요)
 */
@RestController
@RequestMapping("/api/members/me/preferences")
@RequiredArgsConstructor
public class MemberPreferenceController {

    private final MemberPreferenceService preferenceService;

    @GetMapping
    public ApiResponse<List<MemberPreferenceDto>> getMyPreferences(
            @AuthenticationPrincipal MemberPrincipal principal) {
        return ApiResponse.ok(preferenceService.getPreferences(principal.getMemberId()));
    }

    /** 전체 교체. 요청: [ { "category": "MUSICAL" }, { "category": "CONCERT" } ] (빈 배열이면 전부 해제) */
    @PutMapping
    public ApiResponse<List<MemberPreferenceDto>> replaceMyPreferences(
            @AuthenticationPrincipal MemberPrincipal principal,
            @RequestBody List<@Valid MemberPreferenceDto> preferences) {
        return ApiResponse.ok(preferenceService.replacePreferences(principal.getMemberId(), preferences));
    }
}
