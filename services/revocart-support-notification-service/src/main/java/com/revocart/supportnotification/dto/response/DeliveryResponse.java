package com.revocart.supportnotification.dto.response;

import java.time.Instant;
import java.util.UUID;

public record DeliveryResponse(UUID id, String deliveryReference, String templateKey, String eventCategory,
                               String notificationType, boolean critical, UUID userId, String recipientAddress,
                               String channel, String subject, String body, String status, int attemptCount,
                               int maxRetries, int retryIntervalSeconds, Instant nextRetryAt,
                               String lastFailureReason, int escalationLevel, Instant escalatedAt,
                               String dedupeKey, String relatedEntityType, UUID relatedEntityId,
                               Instant createdAt, Instant updatedAt, Instant sentAt) {
}
