package com.revocart.pricingcheckout.repository;

import com.revocart.pricingcheckout.entity.Coupon;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface CouponRepository extends JpaRepository<Coupon, UUID> {
}