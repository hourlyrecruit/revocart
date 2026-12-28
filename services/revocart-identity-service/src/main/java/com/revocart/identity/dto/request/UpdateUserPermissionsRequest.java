package com.revocart.identity.dto.request;

import com.revocart.identity.security.PublicRole;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

@Schema(description = "Request to update user roles and permissions.")
public record UpdateUserPermissionsRequest(
        @Schema(description = "Public roles to keep. Must not be empty.")
        @NotEmpty(message = "At least one public role must be retained")
        List<PublicRole> roles,

        @Schema(description = "Optional permission grants.")
        @Valid
        List<CreateStaffUserRequest.PermissionGrantItem> permissions
) {
}
