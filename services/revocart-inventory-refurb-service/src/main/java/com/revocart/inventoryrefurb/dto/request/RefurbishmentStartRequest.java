package com.revocart.inventoryrefurb.dto.request;

import jakarta.validation.constraints.NotBlank;

import java.util.UUID;

public record RefurbishmentStartRequest(
        @NotBlank(message = "Refurbishment task type is required") String taskType,
        UUID assignedTo,
        String notes
) {
}
