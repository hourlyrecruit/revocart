package com.revocart.identity.event.consumer;

import com.revocart.identity.entity.AccountStatus;
import com.revocart.identity.entity.IdentityAuditLog;
import com.revocart.identity.entity.ProcessedEvent;
import com.revocart.common.event.EventEnvelope;
import com.revocart.identity.event.producer.OutboxService;
import com.revocart.identity.repository.IdentityAuditLogRepository;
import com.revocart.identity.repository.ProcessedEventRepository;
import com.revocart.identity.repository.RefreshSessionRepository;
import com.revocart.identity.repository.UserAccountRepository;
import com.revocart.identity.security.TokenRevocationService;
import com.revocart.identity.repository.UserPermissionRepository;
import com.revocart.identity.service.PermissionGroupService;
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
    private final TokenRevocationService tokenRevocationService;
    private final PermissionGroupService permissionGroupService;

    public StaffOffboardedConsumer(ObjectMapper objectMapper,
                                   ProcessedEventRepository processedEventRepository,
                                   UserAccountRepository userAccountRepository,
                                   UserPermissionRepository userPermissionRepository,
                                   RefreshSessionRepository refreshSessionRepository,
                                   IdentityAuditLogRepository auditLogRepository,
                                   OutboxService outboxService,
                                   TokenRevocationService tokenRevocationService,
                                   PermissionGroupService permissionGroupService) {
        this.objectMapper = objectMapper;
        this.processedEventRepository = processedEventRepository;
        this.userAccountRepository = userAccountRepository;
        this.userPermissionRepository = userPermissionRepository;
        this.refreshSessionRepository = refreshSessionRepository;
        this.auditLogRepository = auditLogRepository;
        this.outboxService = outboxService;
        this.tokenRevocationService = tokenRevocationService;
        this.permissionGroupService = permissionGroupService;
    }

    @KafkaListener(
            topics = "${revocart.identity.topics.staff-offboarded:revocart.workforce.staff.v1}",
            groupId = "${spring.application.name}",
            autoStartup = "${revocart.identity.kafka.consumer-enabled:true}"
    )
    @Transactional
    public void onStaffEvent(String rawMessage) {
        try {
        EventEnvelope envelope;
        try {
            envelope = objectMapper.readValue(rawMessage, EventEnvelope.class);
        } catch (tools.jackson.core.JacksonException exception) {
            log.warn("Consumer received invalid JSON: {}", exception.getMessage());
            throw exception;
        }
        if (envelope != null && envelope.correlationId() != null && !envelope.correlationId().isBlank()) {
            org.slf4j.MDC.put("correlationId", envelope.correlationId());
        }

        if (envelope == null || envelope.eventId() == null) {
            log.warn("Consumer received an event without eventId");
            throw new IllegalArgumentException("Event envelope is missing eventId");
        }
        if (!"StaffOffboarded".equals(envelope.eventType())) {
            log.warn("Consumer received unsupported eventType={}", envelope.eventType());
            throw new IllegalArgumentException("Unsupported event type: " + envelope.eventType());
        }

        Object rawUserId = envelope.payload() == null ? null : envelope.payload().get("userId");
        if (rawUserId == null) {
            log.warn("Consumer received StaffOffboarded event without userId eventId={}", envelope.eventId());
            throw new IllegalArgumentException("StaffOffboarded event is missing required payload field userId");
        }
        UUID userId;
        try {
            userId = UUID.fromString(String.valueOf(rawUserId).trim());
        } catch (IllegalArgumentException exception) {
            log.warn("Consumer received StaffOffboarded event with malformed userId={} eventId={}",
                    rawUserId, envelope.eventId());
            throw new IllegalArgumentException("StaffOffboarded event has malformed userId: " + rawUserId, exception);
        }

        ProcessedEvent.ProcessedEventId processedId = new ProcessedEvent.ProcessedEventId(envelope.eventId(), CONSUMER_GROUP);
        if (processedEventRepository.existsById(processedId)) {
            log.debug("Skipping duplicate StaffOffboarded eventId={}", envelope.eventId());
            return;
        }

        userAccountRepository.findById(userId).ifPresent(user -> {
                userPermissionRepository.deleteByUserId(userId);
                permissionGroupService.invalidateEffectivePermissions(userId);
                user.setAccountStatus(AccountStatus.DEACTIVATED);
                user.setTokenVersion(user.getTokenVersion() + 1);
                userAccountRepository.save(user);
                refreshSessionRepository.revokeAllForUser(userId, Instant.now());
                if (tokenRevocationService != null) {
                    tokenRevocationService.publishTokenVersion(userId, user.getTokenVersion());
                }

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

        ProcessedEvent processed = new ProcessedEvent();
        processed.setEventId(envelope.eventId());
        processed.setConsumerGroup(CONSUMER_GROUP);
        processedEventRepository.save(processed);
            } finally {
            org.slf4j.MDC.remove("correlationId");
        }
}
}
