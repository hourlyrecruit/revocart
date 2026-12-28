package com.revocart.inventoryrefurb.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to complete a refurbishment task.")
public record RefurbishmentCompleteRequest(
        @Schema(description = "Completion notes.") String notes) {
}
