package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Schema(description = "Appointment details.")
public record AppointmentResponse(
        @Schema(description = "Appointment ID.") UUID id,
        @Schema(description = "Selling request ID.") UUID sellingRequestId,
        @Schema(description = "Selling request reference.") String sellingRequestReference,
        @Schema(description = "Customer ID.") UUID customerId,
        @Schema(description = "Customer name.") String customerName,
        @Schema(description = "Customer phone number.") String customerPhone,
        @Schema(description = "Store ID.") UUID storeId,
        @Schema(description = "Store name.") String storeName,
        @Schema(description = "Store city.") String storeCity,
        @Schema(description = "Store address.") String storeAddress,
        @Schema(description = "Store phone number.") String storePhone,
        @Schema(description = "Visit type.") String visitType,
        @Schema(description = "Appointment status.") String status,
        @Schema(description = "Scheduled start time.") Instant scheduledStart,
        @Schema(description = "Scheduled end time.") Instant scheduledEnd,
        @Schema(description = "Address line 1.") String addressLine1,
        @Schema(description = "Address line 2.") String addressLine2,
        @Schema(description = "City.") String city,
        @Schema(description = "State.") String state,
        @Schema(description = "Postal code.") String pincode,
        @Schema(description = "Optional notes.") String notes,
        @Schema(description = "Number of reschedules.") int rescheduleCount,
        @Schema(description = "Cancellation reason, if cancelled.") String cancellationReason,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Last update time.") Instant updatedAt,
        @Schema(description = "Appointment history.") List<HistoryResponse> history) {
}
