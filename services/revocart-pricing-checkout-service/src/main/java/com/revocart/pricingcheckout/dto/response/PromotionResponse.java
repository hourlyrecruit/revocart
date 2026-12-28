package com.revocart.pricingcheckout.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Promotion details.")
public record PromotionResponse(
        @Schema(description = "Promotion ID.") UUID id,
        @Schema(description = "Promotion name.") String name,
        @Schema(description = "Product ID the promotion applies to, if set.") UUID applicableProductId,
        @Schema(description = "Category ID the promotion applies to, if set.") UUID applicableCategoryId,
        @Schema(description = "Discount type.") String discountType,
        @Schema(description = "Discount value.") BigDecimal discountValue,
        @Schema(description = "Minimum quantity.") int minQuantity,
        @Schema(description = "Maximum discount amount.") BigDecimal maxDiscountAmount,
        @Schema(description = "Start time, if set.") Instant startsAt,
        @Schema(description = "End time, if set.") Instant endsAt,
        @Schema(description = "Priority value.") int priority,
        @Schema(description = "True when the promotion is active.") boolean active,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Last update time.") Instant updatedAt) {
}
