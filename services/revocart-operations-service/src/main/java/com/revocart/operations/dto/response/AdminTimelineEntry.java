package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Selling request timeline entry for staff.")
public record AdminTimelineEntry(
        @Schema(description = "Timeline entry ID.") UUID id,
        @Schema(description = "Previous status.") String fromStatus,
        @Schema(description = "New status.") String toStatus,
        @Schema(description = "Event description.") String description,
        @Schema(description = "Internal note.") String internalNote,
        @Schema(description = "User ID that performed the action.") UUID actorId,
        @Schema(description = "Actor role.") String actorRole,
        @Schema(description = "Event time.") Instant occurredAt) {
}
