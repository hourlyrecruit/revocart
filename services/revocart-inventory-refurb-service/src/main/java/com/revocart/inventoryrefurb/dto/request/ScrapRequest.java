package com.revocart.inventoryrefurb.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Request to scrap a device.")
public record ScrapRequest(
        @Schema(description = "Scrap reason.") @NotBlank(message = "A scrap reason is required") String reason) {
}
