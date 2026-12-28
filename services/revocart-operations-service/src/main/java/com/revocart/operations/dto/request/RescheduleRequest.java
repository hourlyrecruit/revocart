package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Request to reschedule an appointment.")
public record RescheduleRequest(
        @Schema(description = "New start time.") Instant scheduledStart,
        @Schema(description = "New end time.") Instant scheduledEnd,
        @Schema(description = "Store ID.") UUID storeId,
        @Schema(description = "Address line 1.") String addressLine1,
        @Schema(description = "Address line 2.") String addressLine2,
        @Schema(description = "City.") String city,
        @Schema(description = "State.") String state,
        @Schema(description = "Postal code.") String pincode,
        @Schema(description = "Optional notes.") String notes,
        @Schema(description = "Reschedule reason.") String reason,
        @Schema(description = "User ID that requested the change.") UUID actorId,
        @Schema(description = "Actor role.") String actorRole,
        @Schema(description = "Customer name.") String customerName,
        @Schema(description = "Customer phone number.") String customerPhone,
        @Schema(description = "Selling request reference.") String sellingRequestReference) {
}
