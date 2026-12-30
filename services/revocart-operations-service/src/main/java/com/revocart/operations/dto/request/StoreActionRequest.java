package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to update a store approval status.")
public record StoreActionRequest(
        @Schema(description = "Supported store action. May be sent as action or status. Supported values: APPROVED, REJECTED, INACTIVE.",
                allowableValues = {"APPROVED", "REJECTED", "INACTIVE"})
        String action,
        @Schema(description = "Alternative field for the supported store action. Supported values: APPROVED, REJECTED, INACTIVE.",
                allowableValues = {"APPROVED", "REJECTED", "INACTIVE"})
        String status) {
}