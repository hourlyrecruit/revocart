package com.revocart.supportnotification.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to record a return decision.")
public record DecisionRequest(
        @Schema(description = "Return decision: APPROVE or REJECT.")
        String decision,
        @Schema(description = "Optional decision note.")
        String note) {
}
