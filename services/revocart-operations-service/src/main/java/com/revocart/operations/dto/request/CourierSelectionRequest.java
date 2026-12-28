package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to select a courier provider for an address.")
public record CourierSelectionRequest(
        @Schema(description = "State.") String state,
        @Schema(description = "City.") String city,
        @Schema(description = "Postal code.") String pincode,
        @Schema(description = "Preferred provider code.") String preferredProviderCode,
        @Schema(description = "Provider code to override the selection.") String overrideProviderCode,
        @Schema(description = "True to include manual providers.") Boolean includeManual) {
}
