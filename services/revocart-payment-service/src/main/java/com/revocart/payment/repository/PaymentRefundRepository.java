package com.revocart.payment.repository;
import com.revocart.payment.entity.PaymentRefund; import java.math.BigDecimal; import java.util.*; import org.springframework.data.jpa.repository.JpaRepository; import org.springframework.data.jpa.repository.Query; import org.springframework.data.repository.query.Param;
public interface PaymentRefundRepository extends JpaRepository<PaymentRefund,UUID> {
 Optional<PaymentRefund> findByIdempotencyKey(String key);
 List<PaymentRefund> findByPayment_Id(UUID paymentId);
 @Query("select coalesce(sum(r.amount),0) from PaymentRefund r where r.payment.id=:paymentId and r.status <> com.revocart.payment.domain.RefundStatus.FAILED") BigDecimal sumReservedRefunds(@Param("paymentId") UUID paymentId);
 @Query("select coalesce(sum(r.amount),0) from PaymentRefund r where r.payment.id=:paymentId and r.status = com.revocart.payment.domain.RefundStatus.COMPLETED") BigDecimal sumCompletedRefunds(@Param("paymentId") UUID paymentId);
 Optional<PaymentRefund> findByGatewayRefundRef(String ref);
 java.util.List<PaymentRefund> findTop50ByStatusOrderByCreatedAtAsc(com.revocart.payment.domain.RefundStatus status);
}
