package com.revocart.identity.repository;

import com.revocart.identity.entity.OutboxReplayAudit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface OutboxReplayAuditRepository extends JpaRepository<OutboxReplayAudit, UUID> {
}