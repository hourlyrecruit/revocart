package com.revocart.identity.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

@Schema(description = "Request to create a staff user.")
public record CreateStaffUserRequest(
        @Schema(description = "Staff user full name.")
        @NotBlank(message = "Full name is required")
        @Size(min = 2, max = 150)
        String fullName,

        @Schema(description = "Staff user email address.")
        @NotBlank(message = "Email is required")
        @Email(message = "Invalid email format")
        String email,

        @Schema(description = "Staff user phone number in E.164 format.")
        @Pattern(regexp = "^\\+[1-9]\\d{7,14}$", message = "Phone must be in E.164 format")
        String phone,

        @Schema(description = "Initial password for the staff user.")
        @NotBlank(message = "Initial password is required")
        @Size(min = 8, max = 128)
        String temporaryPassword,

        @Schema(description = "Optional permission grants.")
        @Valid
        List<PermissionGrantItem> permissions
) {
    @Schema(description = "Permission grant for a user.")
    public record PermissionGrantItem(
            @Schema(description = "Permission code.")
            @NotBlank(message = "Permission code is required")
            String permissionCode,
            @Schema(description = "Optional location scope ID.") UUID locationScope
    ) {
    }
}
