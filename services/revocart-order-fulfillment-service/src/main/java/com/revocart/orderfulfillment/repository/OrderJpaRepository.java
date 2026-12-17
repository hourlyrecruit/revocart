package com.revocart.orderfulfillment.repository;

import com.revocart.orderfulfillment.entity.Order;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface OrderJpaRepository extends JpaRepository<Order, UUID> {
}
