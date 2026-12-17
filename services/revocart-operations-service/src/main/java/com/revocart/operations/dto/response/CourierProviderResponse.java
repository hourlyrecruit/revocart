package com.revocart.operations.dto.response;

import java.time.Instant;
import java.util.UUID;

public record CourierProviderResponse(UUID id, String code, String name, String trackingUrlTemplate,
                                          String apiBaseUrl, String apiKeyConfigRef,
                                          boolean manualSelectionAllowed, boolean automaticSelection,
                                          boolean active, UUID createdBy, Instant createdAt, Instant updatedAt) {
    }
