package com.revocart.inventoryrefurb.dto.request;

import jakarta.validation.constraints.NotBlank;

public record QualityCheckRequest(
        @NotBlank(message = "Check type is required") String checkType,
        @NotBlank(message = "Quality check result is required") String result,
        String notes
) {
}
