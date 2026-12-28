package com.revocart.supportnotification.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Notification delivery log entry.")
public record DeliveryResponse(
        @Schema(description = "Delivery ID.")
        UUID id,
        @Schema(description = "Human-readable delivery reference.")
        String deliveryReference,
        @Schema(description = "Template key used for the delivery, if any.")
        String templateKey,
        @Schema(description = "Event category.")
        String eventCategory,
        @Schema(description = "Notification type.")
        String notificationType,
        @Schema(description = "True if the notification is critical.")
        boolean critical,
        @Schema(description = "Recipient user ID.")
        UUID userId,
        @Schema(description = "Email address, mobile number, or user ID for in-app delivery.")
        String recipientAddress,
        @Schema(description = "Delivery channel: EMAIL, SMS or IN_APP.")
        String channel,
        @Schema(description = "Rendered subject.")
        String subject,
        @Schema(description = "Rendered message body.")
        String body,
        @Schema(description = "Delivery status: PENDING, RETRY_SCHEDULED, SENT, FAILED or ESCALATED.")
        String status,
        @Schema(description = "Number of delivery attempts.")
        int attemptCount,
        @Schema(description = "Maximum retry count.")
        int maxRetries,
        @Schema(description = "Retry interval in seconds.")
        int retryIntervalSeconds,
        @Schema(description = "Next retry time, if scheduled.")
        Instant nextRetryAt,
        @Schema(description = "Last failure reason, if any.")
        String lastFailureReason,
        @Schema(description = "Escalation level.")
        int escalationLevel,
        @Schema(description = "Escalation time, if escalated.")
        Instant escalatedAt,
        @Schema(description = "Dedupe key, if set.")
        String dedupeKey,
        @Schema(description = "Related entity type.")
        String relatedEntityType,
        @Schema(description = "Related entity ID.")
        UUID relatedEntityId,
        @Schema(description = "Creation time.")
        Instant createdAt,
        @Schema(description = "Last update time.")
        Instant updatedAt,
        @Schema(description = "Sent time, if sent.")
        Instant sentAt) {
}
