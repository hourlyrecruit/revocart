package com.revocart.pricingcheckout.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Coupon redemption details.")
public record CouponRedemptionResponse(
        @Schema(description = "Redemption ID.") UUID id,
        @Schema(description = "Coupon ID.") UUID couponId,
        @Schema(description = "User ID.") UUID userId,
        @Schema(description = "Checkout reference.") String checkoutReference,
        @Schema(description = "Order ID, if created.") UUID orderId,
        @Schema(description = "Discount amount.") BigDecimal discountAmount,
        @Schema(description = "Redemption status.") String status,
        @Schema(description = "Creation time.") Instant createdAt) {
}
