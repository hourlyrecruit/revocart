
package com.revocart.inventoryrefurb.dto.request;

import com.revocart.inventoryrefurb.entity.StockUnitStatus;

import jakarta.validation.constraints.NotNull;

public record UpdateInventoryUnitStatusRequest(

        @NotNull(message = "Inventory unit status is required")
        StockUnitStatus status

) {
}
