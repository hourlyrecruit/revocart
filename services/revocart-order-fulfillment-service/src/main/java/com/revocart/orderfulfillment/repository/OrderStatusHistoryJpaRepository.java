package com.revocart.orderfulfillment.repository;

import com.revocart.orderfulfillment.entity.OrderStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface OrderStatusHistoryJpaRepository extends JpaRepository<OrderStatusHistory, UUID> {
}
