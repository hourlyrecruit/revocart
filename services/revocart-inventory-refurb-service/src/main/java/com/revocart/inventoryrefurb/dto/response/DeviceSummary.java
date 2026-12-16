package com.revocart.inventoryrefurb.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record DeviceSummary(
        UUID id,
        String unitCode,
        String sourceType,
        String deviceCategory,
        String brand,
        String model,
        String variant,
        String imei,
        String serialNumber,
        String conditionGrade,
        String qualityStatus,
        String refurbishmentStatus,
        String status,
        UUID catalogProductId,
        String sku,
        WarehouseRef warehouse,
        BigDecimal acquisitionCost,
        String currency,
        UUID sellingRequestId,
        String sellingRequestReference,
        Instant createdAt,
        Instant updatedAt
) {
}
