package com.revocart.payment.repository;
import com.revocart.payment.entity.PaymentReconciliationLog; import java.util.UUID; import org.springframework.data.jpa.repository.JpaRepository;
public interface PaymentReconciliationLogRepository extends JpaRepository<PaymentReconciliationLog,UUID> {}
