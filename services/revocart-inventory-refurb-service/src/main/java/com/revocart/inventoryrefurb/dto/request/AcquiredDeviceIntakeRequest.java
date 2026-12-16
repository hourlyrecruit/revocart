package com.revocart.inventoryrefurb.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

public record AcquiredDeviceIntakeRequest(
        @NotNull(message = "sellingRequestId is required for acquired device intake") UUID sellingRequestId,
        String sellingRequestReference,
        String deviceCategory,
        @NotBlank(message = "Brand is required for acquired device intake") String brand,
        @NotBlank(message = "Model is required for acquired device intake") String model,
        String variant,
        String storage,
        Integer purchaseYear,
        String imeiSerial,
        String imei,
        String serialNumber,
        Map<String, Object> conditionChecklist,
        String conditionNotes,
        String inspectionResult,
        Map<String, Object> inspectionTests,
        BigDecimal acquisitionCost,
        String currency,
        UUID customerId,
        String customerName,
        String customerPhone,
        String city,
        String state
) {
}
