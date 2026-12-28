package com.revocart.identity.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Request to log in.")
public record LoginRequest(
        @Schema(description = "Email address or phone number.")
        @NotBlank(message = "Email or phone identifier is required")
        String identifier,

        @Schema(description = "Account password.")
        @NotBlank(message = "Password is required")
        String password,

        @Schema(description = "Optional device information.") String deviceInfo
) {
}
