package com.revocart.orderfulfillment.repository;

import com.revocart.orderfulfillment.entity.OrderIdempotency;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface OrderIdempotencyJpaRepository extends JpaRepository<OrderIdempotency, UUID> {
}
