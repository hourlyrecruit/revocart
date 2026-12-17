package com.revocart.pricingcheckout.repository;

import com.revocart.pricingcheckout.entity.CheckoutIdempotency;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface CheckoutIdempotencyRepository extends JpaRepository<CheckoutIdempotency, UUID> {
}