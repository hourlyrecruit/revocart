package com.revocart.identity.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

@Schema(description = "Authentication tokens and user summary.")
public record AuthTokenResponse(
        @Schema(description = "JWT access token.") String accessToken,
        @Schema(description = "Refresh token.") String refreshToken,
        @Schema(description = "Token type.") String tokenType,
        @Schema(description = "Access token lifetime in seconds.") long expiresInSeconds,
        @Schema(description = "Summary of the authenticated user.") UserSummary user
) {
    @Schema(description = "Authenticated user summary.")
    public record UserSummary(
            @Schema(description = "User ID.") UUID userId,
            @Schema(description = "Role names.") List<String> roles,
            @Schema(description = "True when the user is internal staff.") boolean isInternalStaff
    ) {
    }
}
