package kr.co.ticketon.booking.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.persistence.*;
import kr.co.ticketon.member.entity.Member;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(
        name = "booking",
        indexes = {
                @Index(
                        name = "idx_booking_member_created",
                        columnList = "member_id, created_at"
                ),
                @Index(
                        name = "idx_booking_schedule_status",
                        columnList = "schedule_id, status"
                ),
                @Index(
                        name = "idx_booking_status_created",
                        columnList = "status, created_at"
                ),
                @Index(
                        name = "idx_booking_status_due",
                        columnList = "status, payment_due_at"
                )
        }
)
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "booking_id")
    private Long bookingId;

    // 예매 번호
    @Column(name = "booking_number", nullable = false, unique = true, length = 50)
    private String bookingNumber;

    // 회원 ID
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    // 공연 회차 ID
    @Column(name = "schedule_id", nullable = false)
    private Long scheduleId;

    // 예매 상태
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private BookingStatus status = BookingStatus.PENDING;

    // 결제 완료 기한
    @Column(name = "payment_due_at")
    private LocalDateTime paymentDueAt;

    // 할인 적용 전 총금액
    @Column(name = "total_amount", precision = 12, scale = 0)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    // 쿠폰 할인 금액
    @Column(name = "coupon_discount", precision = 12, scale = 0)
    private BigDecimal couponDiscount = BigDecimal.ZERO;

    // 사용 포인트
    @Column(name = "point_used", precision = 12, scale = 0)
    private BigDecimal pointUsed = BigDecimal.ZERO;

    // 최종 결제 금액
    @Column(name = "final_amount", precision = 12, scale = 0)
    private BigDecimal finalAmount = BigDecimal.ZERO;

    // 취소 처리 주체: MEMBER, ADMIN, SYSTEM 등
    @Column(name = "cancelled_by", length = 20)
    private String cancelledBy;

    // 취소 수수료
    @Column(name = "cancel_fee", precision = 12, scale = 0)
    private BigDecimal cancelFee = BigDecimal.ZERO;

    // 취소 시각
    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    // 생성 시각
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    // 수정 시각
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected Booking() {
        // JPA 기본 생성자
    }

    public Booking(
            String bookingNumber,
            Member member,
            Long scheduleId,
            LocalDateTime paymentDueAt,
            BigDecimal totalAmount,
            BigDecimal couponDiscount,
            BigDecimal pointUsed,
            BigDecimal finalAmount
    ) {
        this.bookingNumber = bookingNumber;
        this.member = member;
        this.scheduleId = scheduleId;
        this.paymentDueAt = paymentDueAt;
        this.totalAmount = totalAmount;
        this.couponDiscount = couponDiscount;
        this.pointUsed = pointUsed;
        this.finalAmount = finalAmount;
        this.status = BookingStatus.PENDING;
    }

    // 예매 확정
    public void confirm() {
        if (this.status != BookingStatus.PENDING) {
            throw new IllegalStateException("결제 대기 상태의 예매만 확정할 수 있습니다.");
        }

        this.status = BookingStatus.CONFIRMED;
    }

    // 예매 취소
    public void cancel(
            String cancelledBy,
            BigDecimal cancelFee
    ) {
        if (this.status == BookingStatus.CANCELLED) {
            throw new IllegalStateException("이미 취소된 예매입니다.");
        }

        this.status = BookingStatus.CANCELLED;
        this.cancelledBy = cancelledBy;
        this.cancelFee = cancelFee;
        this.cancelledAt = LocalDateTime.now();
    }

    public Long getBookingId() {
        return bookingId;
    }

    public String getBookingNumber() {
        return bookingNumber;
    }

    public Member getMember() {
        return member;
    }

    public Long getScheduleId() {
        return scheduleId;
    }

    public BookingStatus getStatus() {
        return status;
    }

    public LocalDateTime getPaymentDueAt() {
        return paymentDueAt;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public BigDecimal getCouponDiscount() {
        return couponDiscount;
    }

    public BigDecimal getPointUsed() {
        return pointUsed;
    }

    public BigDecimal getFinalAmount() {
        return finalAmount;
    }

    public String getCancelledBy() {
        return cancelledBy;
    }

    public BigDecimal getCancelFee() {
        return cancelFee;
    }

    public LocalDateTime getCancelledAt() {
        return cancelledAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    /**
     * 결제 기한이 지난 예매를 만료 처리한다.
     */
    public void expire() {
        if (this.status != BookingStatus.PENDING) {
            throw new IllegalStateException(
                    "결제 대기 상태의 예매만 만료 처리할 수 있습니다."
            );
        }

        this.status = BookingStatus.EXPIRED;
        this.cancelledBy = "SYSTEM";
        this.cancelledAt = LocalDateTime.now();
    }
}