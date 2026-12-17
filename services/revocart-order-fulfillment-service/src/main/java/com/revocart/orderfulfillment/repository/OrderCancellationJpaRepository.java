package com.revocart.orderfulfillment.repository;

import com.revocart.orderfulfillment.entity.OrderCancellation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface OrderCancellationJpaRepository extends JpaRepository<OrderCancellation, UUID> {
}
