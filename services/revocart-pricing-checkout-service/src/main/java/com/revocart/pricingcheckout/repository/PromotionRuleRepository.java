package com.revocart.pricingcheckout.repository;

import com.revocart.pricingcheckout.entity.PromotionRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface PromotionRuleRepository extends JpaRepository<PromotionRule, UUID> {
}