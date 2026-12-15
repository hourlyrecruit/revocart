package com.revocart.payment.repository;
import com.revocart.payment.entity.PaymentTransaction; import java.util.*; import org.springframework.data.jpa.repository.JpaRepository;
public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction,UUID> {
 Optional<PaymentTransaction> findByIdempotencyKey(String key);
 Optional<PaymentTransaction> findByOrderId(UUID orderId);
 Optional<PaymentTransaction> findByGatewayOrderRef(String ref);
 Optional<PaymentTransaction> findByGatewayPaymentRef(String ref);
 java.util.List<PaymentTransaction> findTop50ByStatusOrderByCreatedAtAsc(com.revocart.payment.domain.PaymentStatus status);
 java.util.List<PaymentTransaction> findTop50ByStatusInAndCreatedAtBeforeOrderByCreatedAtAsc(java.util.Collection<com.revocart.payment.domain.PaymentStatus> statuses,java.time.Instant createdBefore);
}
