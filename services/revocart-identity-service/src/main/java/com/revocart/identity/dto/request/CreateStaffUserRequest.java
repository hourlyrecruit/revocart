package com.revocart.identity.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record CreateStaffUserRequest(
        @NotBlank(message = "Full name is required")
        @Size(min = 2, max = 150)
        String fullName,

        @NotBlank(message = "Email is required")
        @Email(message = "Invalid email format")
        String email,

        @Pattern(regexp = "^\\+[1-9]\\d{7,14}$", message = "Phone must be in E.164 format")
        String phone,

        @NotBlank(message = "Initial password is required")
        @Size(min = 8, max = 128)
        String temporaryPassword,

        @Valid
        List<PermissionGrantItem> permissions
) {
    public record PermissionGrantItem(
            @NotBlank(message = "Permission code is required")
            String permissionCode,
            UUID locationScope
    ) {
    }
}
