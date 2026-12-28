package com.revocart.inventoryrefurb.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Schema(description = "Request to reserve stock.")
public record ReservationRequest(
        @Schema(description = "Reservation reference, up to 64 characters.") @Size(max = 64, message = "Reservation reference must be 64 characters or fewer") String reservationReference,
        @Schema(description = "Reference type: CHECKOUT or ORDER.") @NotBlank(message = "Reservation reference type must be CHECKOUT or ORDER") String referenceType,
        @Schema(description = "Reference ID.") UUID referenceId,
        @Schema(description = "Customer ID.") UUID customerId,
        @Schema(description = "Store ID.") UUID storeId,
        @Schema(description = "Reservation expiry time.") Instant expiresAt,
        @Schema(description = "Reservation items. Must not be empty.") @NotEmpty(message = "At least one reservation item is required") List<@Valid ReservationItemRequest> items
) {
}
