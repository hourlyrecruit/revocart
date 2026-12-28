package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Appointment summary.")
public record AppointmentSummary(
        @Schema(description = "Appointment ID.") UUID id,
        @Schema(description = "Selling request ID.") UUID sellingRequestId,
        @Schema(description = "Selling request reference.") String sellingRequestReference,
        @Schema(description = "Customer ID.") UUID customerId,
        @Schema(description = "Customer name.") String customerName,
        @Schema(description = "Customer phone number.") String customerPhone,
        @Schema(description = "Visit type.") String visitType,
        @Schema(description = "Appointment status.") String status,
        @Schema(description = "Store ID.") UUID storeId,
        @Schema(description = "Store name.") String storeName,
        @Schema(description = "Store city.") String storeCity,
        @Schema(description = "Scheduled start time.") Instant scheduledStart,
        @Schema(description = "Scheduled end time.") Instant scheduledEnd,
        @Schema(description = "City.") String city,
        @Schema(description = "Postal code.") String pincode,
        @Schema(description = "Number of reschedules.") int rescheduleCount) {
}
