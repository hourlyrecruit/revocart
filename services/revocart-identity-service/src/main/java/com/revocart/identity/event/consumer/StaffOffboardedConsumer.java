package com.revocart.identity.event.consumer;

import com.revocart.identity.entity.AccountStatus;
import com.revocart.identity.entity.IdentityAuditLog;
import com.revocart.identity.entity.ProcessedEvent;
import com.revocart.identity.event.EventEnvelope;
import com.revocart.identity.event.producer.OutboxService;
import com.revocart.identity.repository.IdentityAuditLogRepository;
import com.revocart.identity.repository.ProcessedEventRepository;
import com.revocart.identity.repository.RefreshSessionRepository;
import com.revocart.identity.repository.UserAccountRepository;
import com.revocart.identity.repository.UserPermissionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Idempotent Kafka consumer for StaffOffboarded events published by Module 08 Workforce Management.
 */
@Component
public class StaffOffboardedConsumer {

    private static final Logger log = LoggerFactory.getLogger(StaffOffboardedConsumer.class);
    private static final String CONSUMER_GROUP = "revocart-identity-service";

    private final ObjectMapper objectMapper;
    private final ProcessedEventRepository processedEventRepository;
    private final UserAccountRepository userAccountRepository;
    private final UserPermissionRepository userPermissionRepository;
    private final RefreshSessionRepository refreshSessionRepository;
    private final IdentityAuditLogRepository auditLogRepository;
    private final OutboxService outboxService;

    public StaffOffboardedConsumer(ObjectMapper objectMapper,
                                   ProcessedEventRepository processedEventRepository,
                                   UserAccountRepository userAccountRepository,
                                   UserPermissionRepository userPermissionRepository,
                                   RefreshSessionRepository refreshSessionRepository,
                                   IdentityAuditLogRepository auditLogRepository,
                                   OutboxService outboxService) {
        this.objectMapper = objectMapper;
        this.processedEventRepository = processedEventRepository;
        this.userAccountRepository = userAccountRepository;
        this.userPermissionRepository = userPermissionRepository;
        this.refreshSessionRepository = refreshSessionRepository;
        this.auditLogRepository = auditLogRepository;
        this.outboxService = outboxService;
    }

    @KafkaListener(
            topics = "${revocart.identity.topics.staff-offboarded:revocart.workforce.staff.v1}",
            groupId = "${spring.application.name}",
            autoStartup = "${revocart.identity.kafka.consumer-enabled:true}"
    )
    @Transactional
    public void onStaffEvent(String rawMessage) {
        EventEnvelope envelope = objectMapper.readValue(rawMessage, EventEnvelope.class);
        if (envelope.eventId() == null || !"StaffOffboarded".equals(envelope.eventType())) {
            return;
        }

        ProcessedEvent.ProcessedEventId processedId = new ProcessedEvent.ProcessedEventId(envelope.eventId(), CONSUMER_GROUP);
        if (processedEventRepository.existsById(processedId)) {
            log.debug("Skipping duplicate StaffOffboarded eventId={}", envelope.eventId());
            return;
        }

        Object rawUserId = envelope.payload() != null ? envelope.payload().get("userId") : null;
        if (rawUserId != null) {
            UUID userId = UUID.fromString(rawUserId.toString());
            userAccountRepository.findById(userId).ifPresent(user -> {
                userPermissionRepository.deleteByUserId(userId);
                user.setAccountStatus(AccountStatus.DEACTIVATED);
                user.setTokenVersion(user.getTokenVersion() + 1);
                userAccountRepository.save(user);
                refreshSessionRepository.revokeAllForUser(userId, Instant.now());

                IdentityAuditLog audit = new IdentityAuditLog();
                audit.setTargetUserId(userId);
                audit.setAction("STAFF_OFFBOARDED_REVOKED");
                audit.setCorrelationId(envelope.correlationId());
                audit.setMetadata(Map.of("sourceEventId", envelope.eventId().toString()));
                auditLogRepository.save(audit);

                outboxService.enqueue(
                        OutboxService.TOPIC_ACCOUNT_STATUS,
                        "UserAccountStatusChanged",
                        userId.toString(),
                        Map.of(
                                "userId", userId.toString(),
                                "newStatus", AccountStatus.DEACTIVATED.name(),
                                "tokenVersion", user.getTokenVersion()
                        )
                );
            });
        }

        ProcessedEvent processed = new ProcessedEvent();
        processed.setEventId(envelope.eventId());
        processed.setConsumerGroup(CONSUMER_GROUP);
        processedEventRepository.save(processed);
    }
}
