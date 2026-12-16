package com.revocart.inventoryrefurb.dto.request;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record MoveRequest(
        @NotNull(message = "Target warehouse is required") UUID warehouseId,
        String note
) {
}
