package com.revocart.payment.repository;
import com.revocart.payment.entity.PaymentAttempt; import java.util.UUID; import org.springframework.data.jpa.repository.JpaRepository;
public interface PaymentAttemptRepository extends JpaRepository<PaymentAttempt,UUID> { long countByPayment_Id(UUID paymentId); }
