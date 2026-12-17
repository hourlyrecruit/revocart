package com.revocart.orderfulfillment.repository;

import com.revocart.orderfulfillment.entity.OrderShipment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface OrderShipmentJpaRepository extends JpaRepository<OrderShipment, UUID> {
}
