package com.revocart.inventoryrefurb.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record SupplierStockItem(
        UUID catalogProductId,
        String sku,
        @NotBlank(message = "Device category is required") String deviceCategory,
        @NotBlank(message = "Brand is required") String brand,
        @NotBlank(message = "Model is required") String model,
        String variant,
        String storage,
        Integer purchaseYear,
        String conditionGrade,
        @Min(value = 1, message = "Quantity must be between 1 and 500")
        @Max(value = 500, message = "Quantity must be between 1 and 500")
        Integer quantity,
        BigDecimal unitCost,
        String currency,
        List<String> serialNumbers,
        List<String> imeiNumbers
) {
}
