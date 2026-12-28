package com.revocart.identity.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Request to start a password reset.")
public record PasswordResetRequest(
        @Schema(description = "Account email address.") @NotBlank @Email String email) {
}
