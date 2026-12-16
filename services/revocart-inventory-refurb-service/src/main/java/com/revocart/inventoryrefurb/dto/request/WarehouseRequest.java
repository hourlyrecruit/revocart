package com.revocart.inventoryrefurb.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record WarehouseRequest(
        @NotBlank(message = "Warehouse code is required") @Size(max = 32) String code,
        @NotBlank(message = "Warehouse name is required") @Size(max = 120) String name,
        String address,
        String locationType,
        UUID storeId
) {
}
