package com.revocart.inventoryrefurb.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;

@Schema(description = "Request to create or update a warehouse.")
public record WarehouseRequest(
        @Schema(description = "Warehouse code, up to 32 characters.") @NotBlank(message = "Warehouse code is required") @Size(max = 32) String code,
        @Schema(description = "Warehouse name, up to 120 characters.") @NotBlank(message = "Warehouse name is required") @Size(max = 120) String name,
        @Schema(description = "Warehouse address.") String address,
        @Schema(description = "Location type.") String locationType,
        @Schema(description = "Store ID, if the warehouse is linked to a store.") UUID storeId
) {
}
