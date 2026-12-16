package com.revocart.pricingcheckout.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CouponRedemptionResponse(UUID id, UUID couponId, UUID userId, String checkoutReference,
                                       UUID orderId, BigDecimal discountAmount, String status, Instant createdAt) {
}
