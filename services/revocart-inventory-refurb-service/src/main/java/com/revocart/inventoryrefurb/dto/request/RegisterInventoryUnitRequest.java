
package com.revocart.inventoryrefurb.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record RegisterInventoryUnitRequest(

        @NotNull(message = "Inventory balance ID is required")
        @Positive(message = "Inventory balance ID must be positive")
        Long inventoryBalanceId,

        @Size(max = 150, message = "Serial number cannot exceed 150 characters")
        String serialNumber,

        @Size(max = 20, message = "IMEI cannot exceed 20 characters")
        String imei

) {
}
