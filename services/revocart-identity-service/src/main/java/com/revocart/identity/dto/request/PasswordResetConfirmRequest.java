package com.revocart.identity.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Request to confirm a password reset.")
public record PasswordResetConfirmRequest(
        @Schema(description = "Email address or phone number.") @NotBlank String target,
        @Schema(description = "OTP code.") @NotBlank String otpCode,
        @Schema(description = "New password, 12 to 128 characters.") @NotBlank @Size(min = 12, max = 128) String newPassword) {
}
