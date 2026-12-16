package com.revocart.identity.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PasswordResetConfirmRequest(
        @NotBlank String target,
        @NotBlank String otpCode,
        @NotBlank @Size(min = 12, max = 128) String newPassword) {
}