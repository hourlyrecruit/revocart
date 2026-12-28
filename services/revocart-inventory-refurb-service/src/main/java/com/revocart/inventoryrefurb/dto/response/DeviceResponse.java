package com.revocart.inventoryrefurb.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Device details.")
public record DeviceResponse(
        @Schema(description = "Device ID.") UUID id,
        @Schema(description = "Device unit code.") String unitCode,
        @Schema(description = "Device source type.") String sourceType,
        @Schema(description = "Supplier receipt ID.") UUID supplierReceiptId,
        @Schema(description = "Selling request ID.") UUID sellingRequestId,
        @Schema(description = "Selling request reference.") String sellingRequestReference,
        @Schema(description = "Customer ID.") UUID customerId,
        @Schema(description = "Customer name.") String customerName,
        @Schema(description = "Customer phone number.") String customerPhone,
        @Schema(description = "Customer city.") String customerCity,
        @Schema(description = "Customer state.") String customerState,
        @Schema(description = "Catalog product ID.") UUID catalogProductId,
        @Schema(description = "Stock keeping unit.") String sku,
        @Schema(description = "Device category.") String deviceCategory,
        @Schema(description = "Brand.") String brand,
        @Schema(description = "Model.") String model,
        @Schema(description = "Variant.") String variant,
        @Schema(description = "Storage capacity.") String storage,
        @Schema(description = "Purchase year.") Integer purchaseYear,
        @Schema(description = "IMEI number.") String imei,
        @Schema(description = "Serial number.") String serialNumber,
        @Schema(description = "Acquisition cost.") BigDecimal acquisitionCost,
        @Schema(description = "Currency code.") String currency,
        @Schema(description = "Condition grade.") String conditionGrade,
        @Schema(description = "Inspection result.") String inspectionResult,
        @Schema(description = "Inspection findings.") String inspectionFindings,
        @Schema(description = "Inspection test values.") Object inspectionTests,
        @Schema(description = "Condition checklist values.") Object conditionChecklist,
        @Schema(description = "Quality check status.") String qualityStatus,
        @Schema(description = "Refurbishment status.") String refurbishmentStatus,
        @Schema(description = "Device status.") String status,
        @Schema(description = "Warehouse reference.") WarehouseRef warehouse,
        @Schema(description = "Optional notes.") String notes,
        @Schema(description = "User ID that created the device.") UUID createdBy,
        @Schema(description = "User ID that last updated the device.") UUID updatedBy,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Last update time.") Instant updatedAt
) {
}
