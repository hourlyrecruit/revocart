package com.revocart.identity.dto.request;

import com.revocart.identity.security.PublicRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "Full name is required")
        @Size(min = 2, max = 150, message = "Full name must be between 2 and 150 characters")
        String fullName,

        @Email(message = "Invalid email format")
        @Size(max = 255)
        String email,

        @Pattern(regexp = "^\\+[1-9]\\d{7,14}$", message = "Phone must be in E.164 format (e.g. +919876543210)")
        String phone,

        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 128, message = "Password must be between 8 and 128 characters")
        String password,

        @NotNull(message = "Requested role is required")
        PublicRole requestedRole
) {
}
