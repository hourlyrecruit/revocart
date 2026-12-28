package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Schema(description = "Request to create a device selling request.")
public record CreateSellingRequest(
        @Schema(description = "Device category.") String deviceCategory,
        @Schema(description = "Brand.") String brand,
        @Schema(description = "Model.") String model,
        @Schema(description = "Variant.") String variant,
        @Schema(description = "Storage capacity.") String storage,
        @Schema(description = "Purchase year.") Integer purchaseYear,
        @Schema(description = "IMEI or serial number.") String imeiSerial,
        @Schema(description = "Condition checklist values.") Map<String, Object> conditionChecklist,
        @Schema(description = "Included accessories.") List<String> accessories,
        @Schema(description = "Customer notes.") String customerNotes,
        @Schema(description = "Visit type.") String visitType,
        @Schema(description = "Preferred store ID.") UUID preferredStoreId,
        @Schema(description = "Preferred start time.") Instant preferredStart,
        @Schema(description = "Preferred end time.") Instant preferredEnd,
        @Schema(description = "Address line 1.") String addressLine1,
        @Schema(description = "Address line 2.") String addressLine2,
        @Schema(description = "City.") String city,
        @Schema(description = "State.") String state,
        @Schema(description = "Postal code.") String pincode,
        @Schema(description = "Customer name.") String customerName,
        @Schema(description = "Customer phone number.") String customerPhone,
        @Schema(description = "Customer email address.") String customerEmail
) {
}
