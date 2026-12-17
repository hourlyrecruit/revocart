package com.revocart.pricingcheckout.repository;

import com.revocart.pricingcheckout.entity.CartItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface CartItemRepository extends JpaRepository<CartItem, UUID> {
}