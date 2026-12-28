package com.revocart.identity.dto.response;

import com.revocart.identity.security.PublicRole;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "Permissions assigned to a role.")
public record RolePermissionsResponse(
        @Schema(description = "Public role.") PublicRole role,
        @Schema(description = "Permission codes for the role.") List<String> permissions
) {
}
