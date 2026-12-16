package com.revocart.pricingcheckout.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PromotionResponse(UUID id, String name, UUID applicableProductId, UUID applicableCategoryId,
                                String discountType, BigDecimal discountValue, int minQuantity,
                                BigDecimal maxDiscountAmount, Instant startsAt, Instant endsAt,
                                int priority, boolean active, Instant createdAt, Instant updatedAt) {
}
