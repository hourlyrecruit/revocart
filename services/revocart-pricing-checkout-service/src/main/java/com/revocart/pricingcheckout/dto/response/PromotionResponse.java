package com.revocart.pricingcheckout.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PromotionResponse(UUID id, String code, String name, String promotionType,
                               String discountType, BigDecimal discountValue, UUID productId,
                               Instant startsAt, Instant endsAt) {}
