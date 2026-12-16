package com.revocart.pricingcheckout.dto.request;

import java.math.BigDecimal;
import java.util.UUID;

public record ShippingRateRequest(UUID zoneId, String rateType, String courierProvider, BigDecimal baseRate,
                                  BigDecimal freeShippingThreshold, String subsidyType, BigDecimal subsidyValue,
                                  Integer etaMinDays, Integer etaMaxDays) {
}
