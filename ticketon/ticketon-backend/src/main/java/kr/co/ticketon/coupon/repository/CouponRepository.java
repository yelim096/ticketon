package kr.co.ticketon.coupon.repository;

import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import kr.co.ticketon.coupon.entity.Coupon;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CouponRepository extends JpaRepository<Coupon, Long> {

    Optional<Coupon> findByEvent_EventId(Long eventId);

    List<Coupon> findAllByOrderByCreatedAtDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Coupon c WHERE c.couponId = :couponId")
    Optional<Coupon> findByCouponIdForUpdate(
            @Param("couponId") Long couponId
    );
}