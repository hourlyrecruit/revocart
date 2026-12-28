package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

@Schema(description = "Request to create or update a courier service region.")
public record CourierRegionRequest(
        @Schema(description = "State.") String state,
        @Schema(description = "City.") String city,
        @Schema(description = "Pincode prefix.") String pincodePrefix,
        @Schema(description = "Base shipping cost.") BigDecimal baseCost,
        @Schema(description = "Minimum delivery days.") Integer etaMinDays,
        @Schema(description = "Maximum delivery days.") Integer etaMaxDays) {
}
