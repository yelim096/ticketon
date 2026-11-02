package kr.co.ticketon.coupon.controller;

import java.util.List;
import kr.co.ticketon.coupon.dto.response.MemberCouponResponse;
import kr.co.ticketon.coupon.entity.MemberCoupon;
import kr.co.ticketon.coupon.service.CouponService;
import kr.co.ticketon.global.response.ApiResponse;
import kr.co.ticketon.global.security.MemberPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/coupons")
@RequiredArgsConstructor
public class CouponController {

    private final CouponService couponService;

    /**
     * 쿠폰 발급
     */
    @PostMapping("/{couponId}/issue")
    public ResponseEntity<ApiResponse<MemberCouponResponse>> issueCoupon(
            @PathVariable Long couponId,
            @AuthenticationPrincipal MemberPrincipal principal
    ) {

        MemberCouponResponse response =
                couponService.issueCoupon(couponId, principal.getMemberId());

        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    /**
     * 로그인 회원의 쿠폰 목록 조회
     */
    @GetMapping("/my")
    public ResponseEntity<ApiResponse<List<MemberCouponResponse>>> getMyCoupons(
            @AuthenticationPrincipal MemberPrincipal principal
    ) {

        List<MemberCouponResponse> response =
                couponService.getMyCoupons(principal.getMemberId());

        return ResponseEntity.ok(ApiResponse.ok(response));
    }
}