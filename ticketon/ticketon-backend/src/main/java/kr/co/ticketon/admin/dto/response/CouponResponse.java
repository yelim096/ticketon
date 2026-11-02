package kr.co.ticketon.admin.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import kr.co.ticketon.coupon.entity.Coupon;

public record CouponResponse(
        Long couponId,
        Long eventId,
        String name,
        String description,
        String discountType,
        BigDecimal discountValue,
        BigDecimal minOrderAmount,
        BigDecimal maxDiscountAmount,
        LocalDateTime validFrom,
        LocalDateTime validUntil,
        Integer totalQuantity,
        String status,
        LocalDateTime createdAt
) {

    public static CouponResponse from(Coupon coupon) {

        return new CouponResponse(
                coupon.getCouponId(),
                coupon.getEvent() != null
                        ? coupon.getEvent().getEventId() : null,
                coupon.getName(),
                coupon.getDescription(),
                coupon.getDiscountType(),
                coupon.getDiscountValue(),
                coupon.getMinOrderAmount(),
                coupon.getMaxDiscountAmount(),
                coupon.getValidFrom(),
                coupon.getValidUntil(),
                coupon.getTotalQuantity(),
                coupon.getStatus(),
                coupon.getCreatedAt()
        );
    }
}