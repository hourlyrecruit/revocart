package com.revocart.identity.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Request to refresh an access token.")
public record RefreshTokenRequest(
        @Schema(description = "Refresh token.")
        @NotBlank(message = "Refresh token is required")
        String refreshToken,

        @Schema(description = "Optional device information.") String deviceInfo
) {
}
