package com.revocart.pricingcheckout.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Shipping zone details.")
public record ShippingZoneResponse(
        @Schema(description = "Shipping zone ID.") UUID id,
        @Schema(description = "Shipping zone name.") String name,
        @Schema(description = "Country.") String country,
        @Schema(description = "State.") String state,
        @Schema(description = "City.") String city,
        @Schema(description = "Pincode prefix.") String pincodePrefix,
        @Schema(description = "True when the zone is active.") boolean active) {
}
