package com.revocart.inventoryrefurb.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record DeviceResponse(
        UUID id,
        String unitCode,
        String sourceType,
        UUID supplierReceiptId,
        UUID sellingRequestId,
        String sellingRequestReference,
        UUID customerId,
        String customerName,
        String customerPhone,
        String customerCity,
        String customerState,
        UUID catalogProductId,
        String sku,
        String deviceCategory,
        String brand,
        String model,
        String variant,
        String storage,
        Integer purchaseYear,
        String imei,
        String serialNumber,
        BigDecimal acquisitionCost,
        String currency,
        String conditionGrade,
        String inspectionResult,
        String inspectionFindings,
        Object inspectionTests,
        Object conditionChecklist,
        String qualityStatus,
        String refurbishmentStatus,
        String status,
        WarehouseRef warehouse,
        String notes,
        UUID createdBy,
        UUID updatedBy,
        Instant createdAt,
        Instant updatedAt
) {
}
