package kr.co.ticketon.payment.entity;

import jakarta.persistence.*;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "payment", indexes = {
        @Index(name = "idx_payment_booking", columnList = "booking_id"),
        @Index(name = "idx_payment_status_paid", columnList = "status, paid_at")
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "payment_id")
    private Long id;

    // booking 도메인과 결합도를 낮추기 위해 FK 값만 보관
    @Column(name = "booking_id", nullable = false)
    private Long bookingId;

    @Column(name = "payment_key", unique = true, length = 200)
    private String paymentKey;

    @Column(name = "order_id", nullable = false, unique = true, length = 100)
    private String orderId;

    @Column(name = "payment_method", length = 30)
    private String paymentMethod;

    @Column(nullable = false, precision = 12, scale = 0)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentStatus status = PaymentStatus.READY;

    @Column(name = "fail_reason", length = 500)
    private String failReason;

    @Column(name = "refund_amount", nullable = false, precision = 12, scale = 0)
    private BigDecimal refundAmount = BigDecimal.ZERO;

    @Column(name = "paid_at")
    private LocalDateTime paidAt;

    @Column(name = "refunded_at")
    private LocalDateTime refundedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    @PreUpdate
    void onUpdate() { this.updatedAt = LocalDateTime.now(); }

    public static Payment ready(Long bookingId, BigDecimal amount, String orderId) {
        Payment p = new Payment();
        p.bookingId = bookingId;
        p.amount = amount;
        p.orderId = orderId;
        return p;
    }

    public static Payment ready(Long bookingId, BigDecimal amount, String orderId,
                                String paymentKey, String paymentMethod) {
        Payment p = ready(bookingId, amount, orderId);
        p.paymentKey = paymentKey;
        p.paymentMethod = paymentMethod;
        return p;
    }

    public void markPaid(String paymentKey, String method) {
        requireStatus(PaymentStatus.READY);
        this.paymentKey = paymentKey;
        this.paymentMethod = method;
        this.status = PaymentStatus.PAID;
        this.paidAt = LocalDateTime.now();
    }

    public void markFailed(String reason) {
        requireStatus(PaymentStatus.READY);
        this.status = PaymentStatus.FAILED;
        this.failReason = reason;
    }

    /** 결제 전 취소 (결제 마감 시간 초과 등) */
    public void markCancelled() {
        requireStatus(PaymentStatus.READY);
        this.status = PaymentStatus.CANCELLED;
    }

    /** 환불. refundAmount = 결제금액 - 취소수수료 */
    public void markRefunded(BigDecimal refundAmount) {
        requireStatus(PaymentStatus.PAID);
        if (refundAmount.signum() < 0 || refundAmount.compareTo(amount) > 0) {
            throw new BusinessException(ErrorCode.REFUND_AMOUNT_INVALID);
        }
        this.status = PaymentStatus.REFUNDED;
        this.refundAmount = refundAmount;
        this.refundedAt = LocalDateTime.now();
    }

    private void requireStatus(PaymentStatus expected) {
        if (status != expected) throw new BusinessException(ErrorCode.INVALID_PAYMENT_STATUS);
    }
}
