package com.revocart.inventoryrefurb.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Request to map a store.")
public record StoreMappingRequest(
        @Schema(description = "Store ID.") UUID storeId) {
}
