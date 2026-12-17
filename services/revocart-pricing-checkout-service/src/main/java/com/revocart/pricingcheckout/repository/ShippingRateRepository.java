package com.revocart.pricingcheckout.repository;

import com.revocart.pricingcheckout.entity.ShippingRate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ShippingRateRepository extends JpaRepository<ShippingRate, UUID> {
}