package com.revocart.identity.dto.request;

import com.revocart.identity.entity.AccountStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateUserStatusRequest(
        @NotNull(message = "Target account status is required")
        AccountStatus targetStatus,

        @NotBlank(message = "Audit reason is required")
        @Size(max = 500)
        String reason
) {
}
