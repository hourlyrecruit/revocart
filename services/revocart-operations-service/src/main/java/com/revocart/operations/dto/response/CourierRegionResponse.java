package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;

@Schema(description = "Courier service region details.")
public record CourierRegionResponse(
        @Schema(description = "Courier region ID.") UUID id,
        @Schema(description = "Courier provider ID.") UUID courierId,
        @Schema(description = "State.") String state,
        @Schema(description = "City.") String city,
        @Schema(description = "Pincode prefix.") String pincodePrefix,
        @Schema(description = "Base shipping cost.") BigDecimal baseCost,
        @Schema(description = "Minimum delivery days.") int etaMinDays,
        @Schema(description = "Maximum delivery days.") int etaMaxDays,
        @Schema(description = "True when the region is active.") boolean active) {
}
