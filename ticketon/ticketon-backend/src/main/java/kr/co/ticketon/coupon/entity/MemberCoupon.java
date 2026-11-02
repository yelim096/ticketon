package kr.co.ticketon.coupon.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import kr.co.ticketon.booking.entity.Booking;
import kr.co.ticketon.member.entity.Member;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.DynamicUpdate;

@Entity
@Table(
        name = "member_coupon",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_member_coupon",
                        columnNames = {"member_id", "coupon_id"}
                )
        },
        indexes = {
                @Index(
                        name = "idx_member_coupon_status",
                        columnList = "member_id, status"
                )
        }
)
@Getter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
@DynamicUpdate
public class MemberCoupon {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "member_coupon_id")
    private Long memberCouponId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "coupon_id", nullable = false)
    private Coupon coupon;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id")
    private Booking booking;

    @Column(name = "status", nullable = false, length = 20)
    private String status = "AVAILABLE";

    @CreationTimestamp
    @Column(name = "issued_at", nullable = false, updatable = false,
            columnDefinition = "datetime(3)")
    private LocalDateTime issuedAt;

    @Column(name = "used_at", columnDefinition = "datetime(3)")
    private LocalDateTime usedAt;

    public MemberCoupon(Member member, Coupon coupon) {
        this.member = member;
        this.coupon = coupon;
        this.status = "AVAILABLE";
    }
}