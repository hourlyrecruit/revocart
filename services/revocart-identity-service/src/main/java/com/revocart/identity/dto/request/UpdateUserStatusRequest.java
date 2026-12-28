package com.revocart.identity.dto.request;

import com.revocart.identity.entity.AccountStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "Request to update a user account status.")
public record UpdateUserStatusRequest(
        @Schema(description = "Target account status.")
        @NotNull(message = "Target account status is required")
        AccountStatus targetStatus,

        @Schema(description = "Audit reason for the status change.")
        @NotBlank(message = "Audit reason is required")
        @Size(max = 500)
        String reason
) {
}
