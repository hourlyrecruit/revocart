package com.revocart.identity.service;

import com.revocart.identity.config.CorrelationIdFilter;
import com.revocart.identity.entity.IdentityAuditLog;
import com.revocart.identity.repository.IdentityAuditLogRepository;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

/**
 * Writes audit rows for operations that are then rejected, so the record survives the rollback
 * of the business transaction. Uses the same action and metadata conventions as the other
 * identity audit entries.
 */
@Component
public class IdentityAuditRecorder {

    private final IdentityAuditLogRepository auditLogRepository;

    public IdentityAuditRecorder(IdentityAuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordRejected(UUID actorId, UUID targetUserId, String action, Map<String, Object> metadata) {
        IdentityAuditLog audit = new IdentityAuditLog();
        audit.setActorId(actorId);
        audit.setTargetUserId(targetUserId);
        audit.setAction(action);
        audit.setMetadata(metadata);
        audit.setCorrelationId(MDC.get(CorrelationIdFilter.CORRELATION_ID_MDC_KEY));
        auditLogRepository.save(audit);
    }
}
