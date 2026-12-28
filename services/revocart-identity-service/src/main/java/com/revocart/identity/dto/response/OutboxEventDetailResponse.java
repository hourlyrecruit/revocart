package com.revocart.identity.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Outbox event details.")
public record OutboxEventDetailResponse(
        @Schema(description = "Outbox event ID.") UUID eventId,
        @Schema(description = "Aggregate ID.") String aggregateId,
        @Schema(description = "Event type.") String eventType,
        @Schema(description = "Message topic.") String topic,
        @Schema(description = "Event payload as JSON.") String payload,
        @Schema(description = "Event status.") String status,
        @Schema(description = "Number of delivery retries.") int retryCount,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Last failure time, if failed.") Instant failedAt,
        @Schema(description = "Publish time, if published.") Instant publishedAt,
        @Schema(description = "Next retry time, if scheduled.") Instant nextRetryAt,
        @Schema(description = "Last delivery error, if any.") String lastError
) {
}
