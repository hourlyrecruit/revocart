package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Appointment history entry.")
public record HistoryResponse(
        @Schema(description = "History entry ID.") UUID id,
        @Schema(description = "History event.") String event,
        @Schema(description = "Previous start time.") Instant previousStart,
        @Schema(description = "New start time.") Instant newStart,
        @Schema(description = "Previous store ID.") UUID previousStoreId,
        @Schema(description = "New store ID.") UUID newStoreId,
        @Schema(description = "Change reason.") String reason,
        @Schema(description = "User ID that performed the action.") UUID actorId,
        @Schema(description = "Actor role.") String actorRole,
        @Schema(description = "Event time.") Instant occurredAt) {
}
