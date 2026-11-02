package kr.co.ticketon.coupon.repository;

import java.util.List;
import kr.co.ticketon.coupon.entity.MemberCoupon;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MemberCouponRepository extends JpaRepository<MemberCoupon, Long> {

    boolean existsByMember_IdAndCoupon_CouponId(
            Long memberId,
            Long couponId
    );

    long countByCoupon_CouponId(Long couponId);

    List<MemberCoupon> findAllByMember_IdOrderByIssuedAtDesc(
            Long memberId
    );
}