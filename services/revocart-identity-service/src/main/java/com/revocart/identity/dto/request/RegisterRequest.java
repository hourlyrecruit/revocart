package com.revocart.identity.dto.request;

import com.revocart.identity.security.PublicRole;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Request to register a user.")
public record RegisterRequest(
        @Schema(description = "Full name.")
        @NotBlank(message = "Full name is required")
        @Size(min = 2, max = 150, message = "Full name must be between 2 and 150 characters")
        String fullName,

        @Schema(description = "Email address.")
        @Email(message = "Invalid email format")
        @Size(max = 255)
        String email,

        @Schema(description = "Phone number in E.164 format.")
        @Pattern(regexp = "^\\+[1-9]\\d{7,14}$", message = "Phone must be in E.164 format (e.g. +919876543210)")
        String phone,

        @Schema(description = "Password, 8 to 128 characters.")
        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 128, message = "Password must be between 8 and 128 characters")
        String password,

        @Schema(description = "Requested public role.")
        @NotNull(message = "Requested role is required")
        PublicRole requestedRole
) {
}
