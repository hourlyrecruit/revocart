package com.revocart.operations.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to approve or reject a repair estimate.")
public record RepairEstimateRequest(
        @Schema(description = "True if the estimate is approved.") Boolean approved) {
}
