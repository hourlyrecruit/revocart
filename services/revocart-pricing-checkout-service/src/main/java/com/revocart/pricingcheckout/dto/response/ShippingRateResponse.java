package com.revocart.pricingcheckout.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Shipping rate details.")
public record ShippingRateResponse(
        @Schema(description = "Shipping rate ID.") UUID id,
        @Schema(description = "Shipping zone ID.") UUID zoneId,
        @Schema(description = "Shipping rate type.") String rateType,
        @Schema(description = "Courier provider name.") String courierProvider,
        @Schema(description = "Base shipping rate.") BigDecimal baseRate,
        @Schema(description = "Order amount for free shipping.") BigDecimal freeShippingThreshold,
        @Schema(description = "Subsidy type.") String subsidyType,
        @Schema(description = "Subsidy value.") BigDecimal subsidyValue,
        @Schema(description = "Minimum delivery days.") int etaMinDays,
        @Schema(description = "Maximum delivery days.") int etaMaxDays,
        @Schema(description = "True when the rate is active.") boolean active,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Last update time.") Instant updatedAt) {
}
