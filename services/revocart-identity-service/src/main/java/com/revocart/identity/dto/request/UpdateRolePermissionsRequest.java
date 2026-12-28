package com.revocart.identity.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;

@Schema(description = "Request to replace the permissions of a role.")
public record UpdateRolePermissionsRequest(
        @Schema(description = "Permission codes assigned to the role.")
        @NotNull(message = "Permission list is required")
        List<@NotBlank(message = "Permission code must not be blank") String> permissions
) {
}
