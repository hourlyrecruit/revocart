package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

@Schema(description = "Selling request timeline entry for the customer.")
public record CustomerTimelineEntry(
        @Schema(description = "Previous status.") String fromStatus,
        @Schema(description = "New status.") String toStatus,
        @Schema(description = "Event description.") String description,
        @Schema(description = "Event time.") Instant occurredAt) {
}
