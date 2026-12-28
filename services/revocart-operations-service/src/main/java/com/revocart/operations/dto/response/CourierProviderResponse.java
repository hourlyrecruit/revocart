package com.revocart.operations.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Courier provider details.")
public record CourierProviderResponse(
        @Schema(description = "Courier provider ID.") UUID id,
        @Schema(description = "Courier provider code.") String code,
        @Schema(description = "Courier provider name.") String name,
        @Schema(description = "Tracking URL template.") String trackingUrlTemplate,
        @Schema(description = "API base URL.") String apiBaseUrl,
        @Schema(description = "Config reference for the API key.") String apiKeyConfigRef,
        @Schema(description = "True if manual selection is allowed.") boolean manualSelectionAllowed,
        @Schema(description = "True if automatic selection is enabled.") boolean automaticSelection,
        @Schema(description = "True when the provider is active.") boolean active,
        @Schema(description = "User ID that created the provider.") UUID createdBy,
        @Schema(description = "Creation time.") Instant createdAt,
        @Schema(description = "Last update time.") Instant updatedAt) {
}
