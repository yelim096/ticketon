package kr.co.ticketon.coupon.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import kr.co.ticketon.coupon.entity.Coupon;
import kr.co.ticketon.coupon.entity.MemberCoupon;

public record MemberCouponResponse(
        Long memberCouponId,
        Long couponId,
        String couponName,
        String description,
        String discountType,
        BigDecimal discountValue,
        BigDecimal minOrderAmount,
        BigDecimal maxDiscountAmount,
        LocalDateTime validFrom,
        LocalDateTime validUntil,
        String status,
        LocalDateTime issuedAt,
        LocalDateTime usedAt
) {

    public static MemberCouponResponse from(MemberCoupon memberCoupon) {

        Coupon coupon = memberCoupon.getCoupon();

        return new MemberCouponResponse(
                memberCoupon.getMemberCouponId(),
                coupon.getCouponId(),
                coupon.getName(),
                coupon.getDescription(),
                coupon.getDiscountType(),
                coupon.getDiscountValue(),
                coupon.getMinOrderAmount(),
                coupon.getMaxDiscountAmount(),
                coupon.getValidFrom(),
                coupon.getValidUntil(),
                memberCoupon.getStatus(),
                memberCoupon.getIssuedAt(),
                memberCoupon.getUsedAt()
        );
    }
}