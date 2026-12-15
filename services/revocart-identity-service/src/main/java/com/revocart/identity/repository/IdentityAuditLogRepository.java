package com.revocart.identity.repository;

import com.revocart.identity.entity.IdentityAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface IdentityAuditLogRepository extends JpaRepository<IdentityAuditLog, UUID> {
}
