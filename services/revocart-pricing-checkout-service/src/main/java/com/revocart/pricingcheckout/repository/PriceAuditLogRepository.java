package com.revocart.pricingcheckout.repository;

import com.revocart.pricingcheckout.entity.PriceAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface PriceAuditLogRepository extends JpaRepository<PriceAuditLog, UUID> {}
