package com.revocart.inventoryrefurb.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Device summary.")
public record DeviceSummary(
        @Schema(description = "Device ID.") UUID id,
        @Schema(description = "Device unit code.") String unitCode,
        @Schema(description = "Device source type.") String sourceType,
        @Schema(description = "Device category.") String deviceCategory,
        @Schema(description = "Brand.") String brand,
        @Schema(description = "Model.") String model,
        @Schema(description = "Variant.") String variant,
        @Schema(description = "IMEI number.") String imei,
        @Schema(description = "Serial number.") String serialNumber,
        @Schema(description = "Condition grade.") String conditionGrade,
        @Schema(description = "Quality check status.") String qualityStatus,
        @Schema(description = "Refurbishment status.") String refurbishmentStatus,
        @Schema(description = "Device status.") String status,
        @Schema(description = "Catalog product ID.") UUID catalogProductId,
        @Schema(description = "Stock keeping unit.") String sku,
        @Schema(description = "Warehouse reference.") WarehouseRef warehouse,
        @Schema(description = "Acquisition cost.") BigDecimal acquisitionCost,
        @Schema(description = "Currency code.") String currency,
        @Schema(description = "Selling request ID.") UUID sellingRequestId,
        @Schema(description = "Selling request reference.") String sellingRequestReference,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Last update time.") Instant updatedAt
) {
}
