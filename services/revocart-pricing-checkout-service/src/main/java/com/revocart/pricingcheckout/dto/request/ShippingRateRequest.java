package com.revocart.pricingcheckout.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;

@Schema(description = "Request to create or update a shipping rate.")
public record ShippingRateRequest(
        @Schema(description = "Shipping zone ID.") UUID zoneId,
        @Schema(description = "Shipping rate type.") String rateType,
        @Schema(description = "Courier provider name.") String courierProvider,
        @Schema(description = "Base shipping rate.") BigDecimal baseRate,
        @Schema(description = "Order amount for free shipping.") BigDecimal freeShippingThreshold,
        @Schema(description = "Subsidy type.") String subsidyType,
        @Schema(description = "Subsidy value.") BigDecimal subsidyValue,
        @Schema(description = "Minimum delivery days.") Integer etaMinDays,
        @Schema(description = "Maximum delivery days.") Integer etaMaxDays) {
}
