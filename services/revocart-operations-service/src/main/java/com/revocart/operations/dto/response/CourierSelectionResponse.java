package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;

@Schema(description = "Courier selection result.")
public record CourierSelectionResponse(
        @Schema(description = "Selected courier provider.") CourierProviderResponse provider,
        @Schema(description = "Matched courier region.") CourierRegionResponse region,
        @Schema(description = "Shipping cost.") BigDecimal cost,
        @Schema(description = "Estimated minimum delivery days.") Integer etaMinDays,
        @Schema(description = "Estimated maximum delivery days.") Integer etaMaxDays,
        @Schema(description = "Selection rule used.") String rule,
        @Schema(description = "Provider codes evaluated.") List<String> evaluatedProviderCodes) {
}
