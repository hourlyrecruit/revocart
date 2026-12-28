package com.revocart.pricingcheckout.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Coupon details.")
public record CouponResponse(
        @Schema(description = "Coupon ID.") UUID id,
        @Schema(description = "Coupon code.") String code,
        @Schema(description = "Coupon description.") String description,
        @Schema(description = "Discount type.") String discountType,
        @Schema(description = "Discount value.") BigDecimal discountValue,
        @Schema(description = "Minimum order amount required.") BigDecimal minOrderAmount,
        @Schema(description = "Maximum discount amount.") BigDecimal maxDiscountAmount,
        @Schema(description = "Product ID the coupon applies to, if set.") UUID applicableProductId,
        @Schema(description = "Category ID the coupon applies to, if set.") UUID applicableCategoryId,
        @Schema(description = "Start time, if set.") Instant startsAt,
        @Schema(description = "End time, if set.") Instant endsAt,
        @Schema(description = "Total usage limit, if set.") Integer usageLimit,
        @Schema(description = "Usage limit per user.") int perUserLimit,
        @Schema(description = "True when the coupon is active.") boolean active,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Last update time.") Instant updatedAt) {
}
