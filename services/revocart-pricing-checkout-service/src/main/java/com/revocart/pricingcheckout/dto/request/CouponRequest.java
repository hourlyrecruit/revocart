package com.revocart.pricingcheckout.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;

@Schema(description = "Request to create or update a coupon.")
public record CouponRequest(
        @Schema(description = "Coupon code.") String code,
        @Schema(description = "Optional coupon description.") String description,
        @Schema(description = "Discount type.") String discountType,
        @Schema(description = "Discount value.") BigDecimal discountValue,
        @Schema(description = "Minimum order amount required.") BigDecimal minOrderAmount,
        @Schema(description = "Maximum discount amount.") BigDecimal maxDiscountAmount,
        @Schema(description = "Optional product ID that can use the coupon.") UUID applicableProductId,
        @Schema(description = "Optional category ID that can use the coupon.") UUID applicableCategoryId,
        @Schema(description = "Optional start time in ISO-8601 format.") String startsAt,
        @Schema(description = "Optional end time in ISO-8601 format.") String endsAt,
        @Schema(description = "Optional total usage limit.") Integer usageLimit,
        @Schema(description = "Optional usage limit per user.") Integer perUserLimit) {
}
