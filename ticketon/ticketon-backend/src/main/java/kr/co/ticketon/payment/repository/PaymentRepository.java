package kr.co.ticketon.payment.repository;

import kr.co.ticketon.payment.entity.Payment;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    Optional<Payment> findByPaymentKey(String paymentKey);
    Optional<Payment> findFirstByBookingIdOrderByIdDesc(Long bookingId);
}
