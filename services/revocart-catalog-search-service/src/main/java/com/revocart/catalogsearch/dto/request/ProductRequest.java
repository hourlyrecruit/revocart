package com.revocart.catalogsearch.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

@Schema(description = "Request to create or update a product.")
public record ProductRequest(
        @Schema(description = "Stock keeping unit. Maximum 64 characters.")
        @NotBlank(message = "SKU is required") @Size(max = 64) String sku,
        @Schema(description = "Product name. Maximum 200 characters.")
        @NotBlank(message = "Name is required") @Size(max = 200) String name,
        @Schema(description = "Brand name. Maximum 100 characters.")
        @NotBlank(message = "Brand is required") @Size(max = 100) String brand,
        @Schema(description = "Category name. Maximum 100 characters.")
        @NotBlank(message = "Category is required") @Size(max = 100) String category,
        @Schema(description = "Product description.")
        @NotBlank(message = "Description is required") String description,
        @Schema(description = "Product type.")
        @NotBlank(message = "Product type is required") String productType,
        @Schema(description = "Product price. Must be zero or greater.")
        @NotNull(message = "Price is required") @DecimalMin(value = "0.0", message = "Price must be zero or greater") BigDecimal price,
        @Schema(description = "Optional three-letter currency code.")
        @Size(max = 3) String currency,
        @Schema(description = "Optional main image URL.")
        String imageUrl,
        @Schema(description = "Optional product specifications.")
        String specs,
        @Schema(description = "Optional product status.")
        String status,
        @Schema(description = "Optional flag. True marks the product as featured.")
        Boolean featured) {
}
