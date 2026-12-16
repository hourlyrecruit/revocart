package com.revocart.inventoryrefurb.dto.request;

import jakarta.validation.constraints.Min;

public record ProductConfigRequest(
        String inventoryModel,
        @Min(value = 0, message = "Low-stock threshold cannot be negative") Integer lowStockThreshold
) {
}
