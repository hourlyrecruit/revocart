package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Schema(description = "Repair booking details.")
public record RepairBookingResponse(
        @Schema(description = "Repair booking ID.") UUID id,
        @Schema(description = "Device description.") String device,
        @Schema(description = "Reported issue.") String issue,
        @Schema(description = "Repair estimate amount.") BigDecimal estimate,
        @Schema(description = "Repair booking status.") String status,
        @Schema(description = "Booking date.") LocalDate date,
        @Schema(description = "Booking time slot.") String slot
) {
}
