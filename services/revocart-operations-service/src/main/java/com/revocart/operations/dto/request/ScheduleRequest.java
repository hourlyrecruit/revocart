package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Request to schedule an appointment.")
public record ScheduleRequest(
        @Schema(description = "Scheduled start time.") Instant scheduledStart,
        @Schema(description = "Scheduled end time.") Instant scheduledEnd,
        @Schema(description = "Store ID.") UUID storeId,
        @Schema(description = "Optional notes.") String notes) {
}
