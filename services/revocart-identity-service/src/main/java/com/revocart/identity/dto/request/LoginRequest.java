package com.revocart.identity.dto.request;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @NotBlank(message = "Email or phone identifier is required")
        String identifier,

        @NotBlank(message = "Password is required")
        String password,

        String deviceInfo
) {
}
