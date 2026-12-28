package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.UUID;

@Schema(description = "Store details.")
public record StoreResponse(
        @Schema(description = "Store ID.") UUID id,
        @Schema(description = "Store code.") String code,
        @Schema(description = "Store name.") String name,
        @Schema(description = "Address line 1.") String addressLine1,
        @Schema(description = "Address line 2.") String addressLine2,
        @Schema(description = "City.") String city,
        @Schema(description = "State.") String state,
        @Schema(description = "Postal code.") String pincode,
        @Schema(description = "Store phone number.") String phone,
        @Schema(description = "Store email address.") String email,
        @Schema(description = "Working days.") String workingDays,
        @Schema(description = "Opening time.") LocalTime openTime,
        @Schema(description = "Closing time.") LocalTime closeTime,
        @Schema(description = "Slot duration in minutes.") int slotDurationMinutes,
        @Schema(description = "Maximum bookings per slot.") int maxBookingsPerSlot,
        @Schema(description = "Latitude.") BigDecimal latitude,
        @Schema(description = "Longitude.") BigDecimal longitude,
        @Schema(description = "True when the store is active.") boolean active) {
}
