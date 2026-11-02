package kr.co.ticketon.wishlist.controller;

import kr.co.ticketon.global.response.ApiResponse;
import kr.co.ticketon.global.security.MemberPrincipal;
import kr.co.ticketon.wishlist.dto.WishlistDto;
import kr.co.ticketon.wishlist.service.WishlistService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 찜(Wishlist) API (로그인 필요 - SecurityConfig 의 /api/** 기본 인증 정책)
 * 회원 ID 는 요청으로 받지 않고 항상 인증 정보(MemberPrincipal)에서 가져온다.
 */
@RestController
@RequestMapping("/api/wishlist")
@RequiredArgsConstructor
public class WishlistController {

    private final WishlistService wishlistService;

    /** 찜 등록. 이미 찜한 공연이어도 성공. 없는 공연이면 404 PERFORMANCE_NOT_FOUND */
    @PostMapping("/{mt20id}")
    public ApiResponse<Void> addWishlist(@AuthenticationPrincipal MemberPrincipal principal,
                                         @PathVariable String mt20id) {
        wishlistService.addWishlist(principal.getMemberId(), mt20id);
        return ApiResponse.ok();
    }

    /** 찜 해제. 찜하지 않은 공연이어도 성공 */
    @DeleteMapping("/{mt20id}")
    public ApiResponse<Void> removeWishlist(@AuthenticationPrincipal MemberPrincipal principal,
                                            @PathVariable String mt20id) {
        wishlistService.removeWishlist(principal.getMemberId(), mt20id);
        return ApiResponse.ok();
    }

    /** 내 찜 목록 (최근 등록순) */
    @GetMapping
    public ApiResponse<List<WishlistDto>> getWishlist(@AuthenticationPrincipal MemberPrincipal principal) {
        return ApiResponse.ok(wishlistService.getWishlist(principal.getMemberId()));
    }

    /** 특정 공연 찜 여부. 응답 data: { "wished": true|false } */
    @GetMapping("/{mt20id}/check")
    public ApiResponse<Map<String, Boolean>> checkWishlist(@AuthenticationPrincipal MemberPrincipal principal,
                                                           @PathVariable String mt20id) {
        boolean wished = wishlistService.isWished(principal.getMemberId(), mt20id);
        return ApiResponse.ok(Map.of("wished", wished));
    }
}
