package com.revocart.pricingcheckout.repository;

import com.revocart.pricingcheckout.entity.GstRegistration;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface GstRegistrationRepository extends JpaRepository<GstRegistration, UUID> {
}