package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Booking slot details.")
public record SlotResponse(
        @Schema(description = "Slot start time.") java.time.Instant start,
        @Schema(description = "Slot end time.") java.time.Instant end,
        @Schema(description = "True if the slot is available.") boolean available,
        @Schema(description = "Remaining bookings.") int remaining) {
}
