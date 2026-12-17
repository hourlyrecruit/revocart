
package com.revocart.inventoryrefurb.dto.request;

import com.revocart.inventoryrefurb.entity.ProductCondition;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record AddInventoryRequest(

        @NotNull(message = "Product ID is required")
        @Positive(message = "Product ID must be positive")
        Long productId,

        @NotBlank(message = "SKU is required")
        String sku,

        @NotNull(message = "Location ID is required")
        @Positive(message = "Location ID must be positive")
        Long locationId,

        @NotNull(message = "Product condition is required")
        ProductCondition productCondition,

        @NotNull(message = "Quantity is required")
        @Positive(message = "Quantity must be greater than zero")
        Integer quantity

) {
}
