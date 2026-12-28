package com.revocart.identity.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to log out.")
public record LogoutRequest(
        @Schema(description = "Optional refresh token to revoke.") String refreshToken,
        @Schema(description = "True to revoke all sessions for the user.") boolean revokeAllSessions
) {
}
