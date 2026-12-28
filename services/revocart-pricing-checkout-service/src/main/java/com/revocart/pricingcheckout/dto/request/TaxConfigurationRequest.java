package com.revocart.pricingcheckout.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;

@Schema(description = "Request to create or update a tax configuration.")
public record TaxConfigurationRequest(
        @Schema(description = "Category ID, if the tax applies to a category.") UUID categoryId,
        @Schema(description = "Product ID, if the tax applies to a product.") UUID productId,
        @Schema(description = "HSN or SAC code.") String hsnSac,
        @Schema(description = "GST rate.") BigDecimal gstRate) {
}
