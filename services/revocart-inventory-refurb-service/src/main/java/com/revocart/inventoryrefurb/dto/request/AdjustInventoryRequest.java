
package com.revocart.inventoryrefurb.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record AdjustInventoryRequest(

        @NotNull(message = "Adjustment quantity is required")
        Integer quantity,

        @NotBlank(message = "Adjustment reason is required")
        String reason

) {
}
