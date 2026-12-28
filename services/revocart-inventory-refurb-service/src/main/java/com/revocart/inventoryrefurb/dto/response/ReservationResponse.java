package com.revocart.inventoryrefurb.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Schema(description = "Stock reservation details.")
public record ReservationResponse(
        @Schema(description = "Reservation ID.") UUID id,
        @Schema(description = "Reservation reference.") String reservationReference,
        @Schema(description = "Reference type.") String referenceType,
        @Schema(description = "Reference ID.") UUID referenceId,
        @Schema(description = "Customer ID.") UUID customerId,
        @Schema(description = "Reservation status.") String status,
        @Schema(description = "Reservation expiry time.") Instant expiresAt,
        @Schema(description = "Commit time, if committed.") Instant committedAt,
        @Schema(description = "Release time, if released.") Instant releasedAt,
        @Schema(description = "Release reason, if released.") String releaseReason,
        @Schema(description = "Reservation items.") List<ReservationItemResponse> items,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Last update time.") Instant updatedAt
) {
}
