
package kr.co.ticketon.event.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import kr.co.ticketon.coupon.entity.Coupon;

public record EventCouponResponse(
        Long couponId,
        String name,
        String description,
        String discountType,
        BigDecimal discountValue,
        BigDecimal minOrderAmount,
        BigDecimal maxDiscountAmount,
        LocalDateTime validFrom,
        LocalDateTime validUntil,
        Integer totalQuantity,
        long issuedCount,
        Long remainingQuantity,
        String status,
        boolean alreadyIssued
) {

    public static EventCouponResponse from(
            Coupon coupon,
            long issuedCount,
            boolean alreadyIssued
    ) {
        Integer totalQuantity = coupon.getTotalQuantity();

        Long remainingQuantity = totalQuantity == null
                ? null
                : Math.max(0L, totalQuantity.longValue() - issuedCount);

        return new EventCouponResponse(
                coupon.getCouponId(),
                coupon.getName(),
                coupon.getDescription(),
                coupon.getDiscountType(),
                coupon.getDiscountValue(),
                coupon.getMinOrderAmount(),
                coupon.getMaxDiscountAmount(),
                coupon.getValidFrom(),
                coupon.getValidUntil(),
                totalQuantity,
                issuedCount,
                remainingQuantity,
                coupon.getStatus(),
                alreadyIssued
        );
    }
}
