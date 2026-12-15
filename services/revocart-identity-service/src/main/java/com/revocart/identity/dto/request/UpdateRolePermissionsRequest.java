package com.revocart.identity.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record UpdateRolePermissionsRequest(
        @NotNull(message = "Permission list is required")
        List<@NotBlank(message = "Permission code must not be blank") String> permissions
) {
}
