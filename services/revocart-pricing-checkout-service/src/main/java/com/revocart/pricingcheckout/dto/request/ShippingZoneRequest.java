package com.revocart.pricingcheckout.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to create or update a shipping zone.")
public record ShippingZoneRequest(
        @Schema(description = "Shipping zone name.") String name,
        @Schema(description = "Country.") String country,
        @Schema(description = "State.") String state,
        @Schema(description = "City.") String city,
        @Schema(description = "Pincode prefix.") String pincodePrefix) {
}
