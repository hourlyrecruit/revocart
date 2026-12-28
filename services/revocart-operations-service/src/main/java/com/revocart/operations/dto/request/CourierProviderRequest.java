package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to create or update a courier provider.")
public record CourierProviderRequest(
        @Schema(description = "Courier provider code.") String code,
        @Schema(description = "Courier provider name.") String name,
        @Schema(description = "Tracking URL template.") String trackingUrlTemplate,
        @Schema(description = "API base URL.") String apiBaseUrl,
        @Schema(description = "Config reference for the API key.") String apiKeyConfigRef,
        @Schema(description = "True if manual selection is allowed.") Boolean manualSelectionAllowed,
        @Schema(description = "True if automatic selection is enabled.") Boolean automaticSelection) {
}
