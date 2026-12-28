package com.revocart.inventoryrefurb.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

@Schema(description = "Request to record intake of an acquired device.")
public record AcquiredDeviceIntakeRequest(
        @Schema(description = "Selling request ID.") @NotNull(message = "sellingRequestId is required for acquired device intake") UUID sellingRequestId,
        @Schema(description = "Selling request reference.") String sellingRequestReference,
        @Schema(description = "Device category.") String deviceCategory,
        @Schema(description = "Brand.") @NotBlank(message = "Brand is required for acquired device intake") String brand,
        @Schema(description = "Model.") @NotBlank(message = "Model is required for acquired device intake") String model,
        @Schema(description = "Variant.") String variant,
        @Schema(description = "Storage capacity.") String storage,
        @Schema(description = "Purchase year.") Integer purchaseYear,
        @Schema(description = "IMEI or serial number.") String imeiSerial,
        @Schema(description = "IMEI number.") String imei,
        @Schema(description = "Serial number.") String serialNumber,
        @Schema(description = "Condition checklist values.") Map<String, Object> conditionChecklist,
        @Schema(description = "Condition notes.") String conditionNotes,
        @Schema(description = "Inspection result.") String inspectionResult,
        @Schema(description = "Inspection test values.") Map<String, Object> inspectionTests,
        @Schema(description = "Acquisition cost.") BigDecimal acquisitionCost,
        @Schema(description = "Currency code.") String currency,
        @Schema(description = "Customer ID.") UUID customerId,
        @Schema(description = "Customer name.") String customerName,
        @Schema(description = "Customer phone number.") String customerPhone,
        @Schema(description = "City.") String city,
        @Schema(description = "State.") String state
) {
}
