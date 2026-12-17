package com.revocart.pricingcheckout.repository;

import com.revocart.pricingcheckout.entity.TaxConfiguration;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface TaxConfigurationRepository extends JpaRepository<TaxConfiguration, UUID> {
}