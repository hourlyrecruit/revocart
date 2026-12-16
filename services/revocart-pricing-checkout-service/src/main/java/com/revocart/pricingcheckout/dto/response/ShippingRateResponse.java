package com.revocart.pricingcheckout.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ShippingRateResponse(UUID id, UUID zoneId, String rateType, String courierProvider,
                                   BigDecimal baseRate, BigDecimal freeShippingThreshold, String subsidyType,
                                   BigDecimal subsidyValue, int etaMinDays, int etaMaxDays, boolean active,
                                   Instant createdAt, Instant updatedAt) {
}
