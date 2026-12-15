package com.revocart.identity.dto.request;

import com.revocart.identity.security.PublicRole;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record UpdateUserPermissionsRequest(
        @NotEmpty(message = "At least one public role must be retained")
        List<PublicRole> roles,

        @Valid
        List<CreateStaffUserRequest.PermissionGrantItem> permissions
) {
}
