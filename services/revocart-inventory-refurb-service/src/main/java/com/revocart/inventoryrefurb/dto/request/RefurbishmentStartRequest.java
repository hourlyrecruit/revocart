package com.revocart.inventoryrefurb.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import java.util.UUID;

@Schema(description = "Request to start a refurbishment task.")
public record RefurbishmentStartRequest(
        @Schema(description = "Refurbishment task type.") @NotBlank(message = "Refurbishment task type is required") String taskType,
        @Schema(description = "User ID assigned to the task.") UUID assignedTo,
        @Schema(description = "Optional notes.") String notes
) {
}
