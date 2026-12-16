package com.revocart.pricingcheckout.dto.request;

import java.math.BigDecimal;
import java.util.UUID;

public record CouponRequest(String code, String description, String discountType, BigDecimal discountValue,
                            BigDecimal minOrderAmount, BigDecimal maxDiscountAmount, UUID applicableProductId,
                            UUID applicableCategoryId, String startsAt, String endsAt, Integer usageLimit,
                            Integer perUserLimit) {
}
