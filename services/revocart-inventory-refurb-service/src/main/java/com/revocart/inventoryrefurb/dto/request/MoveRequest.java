package com.revocart.inventoryrefurb.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

@Schema(description = "Request to move stock to a warehouse.")
public record MoveRequest(
        @Schema(description = "Target warehouse ID.") @NotNull(message = "Target warehouse is required") UUID warehouseId,
        @Schema(description = "Optional note.") String note
) {
}
