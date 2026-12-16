
package com.revocart.catalogsearch.dto.request;

import com.revocart.catalogsearch.entity.ProductType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CreateProductRequest(

        @NotNull(message = "Product model ID is required")
        UUID modelId,

        @NotBlank(message = "Product SKU is required")
        @Size(min = 3, max = 64,
                message = "SKU must contain between 3 and 64 characters")
        @Pattern(
                regexp = "^[A-Za-z0-9_-]+$",
                message = "SKU can contain only letters, numbers, hyphens and underscores"
        )
        String sku,

        @NotBlank(message = "Product title is required")
        @Size(max = 255,
                message = "Product title must not exceed 255 characters")
        String title,

        @NotNull(message = "Product type is required")
        ProductType productType,

        @Size(max = 32,
                message = "Refurbishment grade must not exceed 32 characters")
        String refurbishmentGrade,

        @Size(max = 2000,
                message = "Description must not exceed 2000 characters")
        String description

) {
}
