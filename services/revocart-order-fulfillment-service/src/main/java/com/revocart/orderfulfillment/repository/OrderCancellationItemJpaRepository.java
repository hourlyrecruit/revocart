package com.revocart.orderfulfillment.repository;

import com.revocart.orderfulfillment.entity.OrderCancellationItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface OrderCancellationItemJpaRepository extends JpaRepository<OrderCancellationItem, UUID> {
}
