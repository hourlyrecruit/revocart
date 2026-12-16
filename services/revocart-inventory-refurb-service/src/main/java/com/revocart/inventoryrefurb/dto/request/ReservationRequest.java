package com.revocart.inventoryrefurb.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ReservationRequest(
        @Size(max = 64, message = "Reservation reference must be 64 characters or fewer") String reservationReference,
        @NotBlank(message = "Reservation reference type must be CHECKOUT or ORDER") String referenceType,
        UUID referenceId,
        UUID customerId,
        UUID storeId,
        Instant expiresAt,
        @NotEmpty(message = "At least one reservation item is required") List<@Valid ReservationItemRequest> items
) {
}
