package com.revocart.payment.repository;

import com.revocart.payment.entity.SellingPayment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface SellingPaymentRepository extends JpaRepository<SellingPayment, UUID> {
}