package com.revocart.catalogsearch.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record ProductRequest(
        @NotBlank(message = "SKU is required") @Size(max = 64) String sku,
        @NotBlank(message = "Name is required") @Size(max = 200) String name,
        @NotBlank(message = "Brand is required") @Size(max = 100) String brand,
        @NotBlank(message = "Category is required") @Size(max = 100) String category,
        @NotBlank(message = "Description is required") String description,
        @NotBlank(message = "Product type is required") String productType,
        @NotNull(message = "Price is required") @DecimalMin(value = "0.0", message = "Price must be zero or greater") BigDecimal price,
        @Size(max = 3) String currency,
        String imageUrl,
        String specs,
        String status,
        Boolean featured
) {
}
