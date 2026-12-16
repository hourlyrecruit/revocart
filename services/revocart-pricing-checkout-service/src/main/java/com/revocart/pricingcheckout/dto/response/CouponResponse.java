package com.revocart.pricingcheckout.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CouponResponse(UUID id, String code, String description, String discountType,
                             BigDecimal discountValue, BigDecimal minOrderAmount, BigDecimal maxDiscountAmount,
                             UUID applicableProductId, UUID applicableCategoryId, Instant startsAt,
                             Instant endsAt, Integer usageLimit, int perUserLimit, boolean active,
                             Instant createdAt, Instant updatedAt) {
}
