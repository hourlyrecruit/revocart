package com.revocart.supportnotification.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;

@Schema(description = "Request to schedule a return pickup.")
public record SchedulePickupRequest(
        @Schema(description = "Pickup date and time in ISO-8601 format with offset.")
        OffsetDateTime pickupScheduledAt,
        @Schema(description = "Optional pickup address. Existing address is kept when null.")
        String pickupAddress) {
}
