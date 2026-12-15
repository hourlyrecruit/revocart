package com.revocart.pricingcheckout.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PriceResponse(UUID productId, BigDecimal baseMrp, BigDecimal sellingPrice, String currency,
                            BigDecimal campaignDiscount, BigDecimal campaignPrice, Instant effectiveFrom,
                            Instant effectiveTo) {}
