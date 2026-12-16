package com.revocart.pricingcheckout.dto.request;

import java.math.BigDecimal;
import java.util.UUID;

public record PromotionRequest(String name, UUID applicableProductId, UUID applicableCategoryId,
                               String discountType, BigDecimal discountValue, Integer minQuantity,
                               BigDecimal maxDiscountAmount, String startsAt, String endsAt, Integer priority) {
}
