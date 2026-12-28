package com.revocart.pricingcheckout.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;

@Schema(description = "Request to create or update a promotion.")
public record PromotionRequest(
        @Schema(description = "Promotion name.") String name,
        @Schema(description = "Optional product ID the promotion applies to.") UUID applicableProductId,
        @Schema(description = "Optional category ID the promotion applies to.") UUID applicableCategoryId,
        @Schema(description = "Discount type.") String discountType,
        @Schema(description = "Discount value.") BigDecimal discountValue,
        @Schema(description = "Minimum quantity.") Integer minQuantity,
        @Schema(description = "Maximum discount amount.") BigDecimal maxDiscountAmount,
        @Schema(description = "Optional start time in ISO-8601 format.") String startsAt,
        @Schema(description = "Optional end time in ISO-8601 format.") String endsAt,
        @Schema(description = "Priority value.") Integer priority) {
}
