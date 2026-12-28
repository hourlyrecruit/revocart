package com.revocart.identity.dto.response;

import com.revocart.identity.entity.AccountStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Schema(description = "User profile details.")
public record UserProfileResponse(
        @Schema(description = "User ID.") UUID userId,
        @Schema(description = "Full name.") String fullName,
        @Schema(description = "Email address.") String email,
        @Schema(description = "Phone number.") String phone,
        @Schema(description = "Account status.") AccountStatus accountStatus,
        @Schema(description = "True when the user is internal staff.") boolean isInternalStaff,
        @Schema(description = "Role names.") List<String> roles,
        @Schema(description = "Direct permission grants.") List<PermissionGrantResponse> permissions,
        @Schema(description = "Account creation time.") Instant createdAt
) {
    @Schema(description = "Permission grant for the user.")
    public record PermissionGrantResponse(
            @Schema(description = "Permission code.") String code,
            @Schema(description = "Optional location scope ID.") UUID locationScope
    ) {
    }
}
