package com.revocart.orderfulfillment.repository;

import com.revocart.orderfulfillment.entity.OrderShipmentItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface OrderShipmentItemJpaRepository extends JpaRepository<OrderShipmentItem, UUID> {
}
