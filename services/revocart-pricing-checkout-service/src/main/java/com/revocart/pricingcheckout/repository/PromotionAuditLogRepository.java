package com.revocart.pricingcheckout.repository;

import com.revocart.pricingcheckout.entity.PromotionAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface PromotionAuditLogRepository extends JpaRepository<PromotionAuditLog, UUID> {}
