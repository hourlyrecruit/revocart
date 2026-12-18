package com.revocart.payment.repository;

import com.revocart.payment.entity.PurchasePayment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PurchasePaymentRepository extends JpaRepository<PurchasePayment, UUID> {
    Optional<PurchasePayment> findFirstByOrderIdOrderByCreatedAtDesc(UUID orderId);
}