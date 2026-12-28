package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.UUID;

@Schema(description = "Request to book a repair.")
public record RepairBookingRequest(
        @Schema(description = "Device description.") String device,
        @Schema(description = "Reported issue.") String issue,
        @Schema(description = "Store ID.") UUID storeId,
        @Schema(description = "Booking date.") LocalDate date,
        @Schema(description = "Booking time slot.") String slot,
        @Schema(description = "Optional notes.") String notes
) {
}
