package com.revocart.inventoryrefurb.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Inventory movement details.")
public record MovementResponse(
        @Schema(description = "Movement ID.") UUID id,
        @Schema(description = "Movement type.") String movementType,
        @Schema(description = "Previous status.") String fromStatus,
        @Schema(description = "New status.") String toStatus,
        @Schema(description = "Source warehouse ID.") UUID fromWarehouseId,
        @Schema(description = "Destination warehouse ID.") UUID toWarehouseId,
        @Schema(description = "Reference type.") String referenceType,
        @Schema(description = "Reference ID.") UUID referenceId,
        @Schema(description = "Movement details.") String details,
        @Schema(description = "User ID that recorded the movement.") UUID actorId,
        @Schema(description = "Actor role.") String actorRole,
        @Schema(description = "Creation time.") Instant createdAt
) {
}
