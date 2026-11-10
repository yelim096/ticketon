
package kr.co.ticketon.admin.controller;

import java.util.List;

import jakarta.validation.Valid;

import kr.co.ticketon.admin.dto.request.CouponRequest;
import kr.co.ticketon.admin.dto.response.CouponResponse;
import kr.co.ticketon.admin.service.AdminCouponService;
import kr.co.ticketon.coupon.dto.response.MemberCouponResponse;
import kr.co.ticketon.global.response.ApiResponse;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/coupons")
@RequiredArgsConstructor
public class AdminCouponController {

    private final AdminCouponService adminCouponService;

    /*
     * 쿠폰 등록
     */
    @PostMapping
    public ResponseEntity<ApiResponse<CouponResponse>> createCoupon(
            @Valid @RequestBody CouponRequest request
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(adminCouponService.createCoupon(request))
        );
    }

    /*
     * 쿠폰 전체 조회
     */
    @GetMapping
    public ResponseEntity<ApiResponse<List<CouponResponse>>> getCoupons() {

        return ResponseEntity.ok(
                ApiResponse.ok(adminCouponService.getCoupons())
        );
    }

    /*
     * 쿠폰 상세 조회
     */
    @GetMapping("/{couponId}")
    public ResponseEntity<ApiResponse<CouponResponse>> getCoupon(
            @PathVariable Long couponId
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(adminCouponService.getCoupon(couponId))
        );
    }

    /*
     * 이벤트별 쿠폰 조회
     */
    @GetMapping("/event/{eventId}")
    public ResponseEntity<ApiResponse<CouponResponse>> getCouponByEvent(
            @PathVariable Long eventId
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(
                        adminCouponService.getCouponByEvent(eventId)
                )
        );
    }

    /*
     * 쿠폰 수정
     */
    @PutMapping("/{couponId}")
    public ResponseEntity<ApiResponse<CouponResponse>> updateCoupon(
            @PathVariable Long couponId,
            @Valid @RequestBody CouponRequest request
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(
                        adminCouponService.updateCoupon(couponId, request)
                )
        );
    }

    /*
     * 쿠폰 비활성화
     */
    @PatchMapping("/{couponId}/deactivate")
    public ResponseEntity<ApiResponse<CouponResponse>> deactivateCoupon(
            @PathVariable Long couponId
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(
                        adminCouponService.deactivateCoupon(couponId)
                )
        );
    }

    /*
     * 관리자 회원 직접 쿠폰 발급
     */
    @PostMapping("/{couponId}/issue")
    public ResponseEntity<ApiResponse<MemberCouponResponse>> issueCouponToMember(
            @PathVariable Long couponId,
            @Valid @RequestBody DirectCouponIssueRequest request
    ) {
        return ResponseEntity.ok(
                ApiResponse.ok(
                        adminCouponService.issueCouponToMember(
                                couponId,
                                request.loginId(),
                                request.nickname()
                        )
                )
        );
    }

    /*
     * 직접 발급 요청 데이터
     */
    public record DirectCouponIssueRequest(
            @jakarta.validation.constraints.NotBlank
            String loginId,

            @jakarta.validation.constraints.NotBlank
            String nickname
    ) {
    }
}
