package com.revocart.orderfulfillment.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Order status history entry.")
public record OrderHistoryResponse(
        @Schema(description = "History entry ID.") UUID id,
        @Schema(description = "Previous order status.") String fromStatus,
        @Schema(description = "New order status.") String toStatus,
        @Schema(description = "User ID that changed the status.") UUID actorId,
        @Schema(description = "Actor role.") String actorRole,
        @Schema(description = "Optional note.") String note,
        @Schema(description = "Time of the change.") Instant occurredAt) {
}
