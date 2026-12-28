package com.revocart.pricingcheckout.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Tax configuration details.")
public record TaxConfigurationResponse(
        @Schema(description = "Tax configuration ID.") UUID id,
        @Schema(description = "Category ID, if the tax applies to a category.") UUID categoryId,
        @Schema(description = "Product ID, if the tax applies to a product.") UUID productId,
        @Schema(description = "HSN or SAC code.") String hsnSac,
        @Schema(description = "GST rate.") BigDecimal gstRate,
        @Schema(description = "True when the configuration is active.") boolean active,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Last update time.") Instant updatedAt) {
}
