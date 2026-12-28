package com.revocart.supportnotification.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.util.UUID;

@Schema(description = "Request to schedule a warranty inspection appointment.")
public record AppointmentRequest(
        @Schema(description = "Appointment mode: HOME_COURIER_PICKUP, STORE_HANDOVER or INSPECTION.")
        String mode,
        @Schema(description = "Appointment date and time in ISO-8601 format with offset.")
        OffsetDateTime scheduledAt,
        @Schema(description = "Store ID for STORE_HANDOVER. Required for store handover.")
        UUID storeId,
        @Schema(description = "Pickup or inspection address. Required for HOME_COURIER_PICKUP and INSPECTION.")
        String pickupAddress,
        @Schema(description = "Optional appointment notes.")
        String notes) {
}
