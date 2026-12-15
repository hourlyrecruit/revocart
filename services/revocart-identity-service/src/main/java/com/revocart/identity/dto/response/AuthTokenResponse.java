package com.revocart.identity.dto.response;

import java.util.List;
import java.util.UUID;

public record AuthTokenResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresInSeconds,
        UserSummary user
) {
    public record UserSummary(
            UUID userId,
            List<String> roles,
            boolean isInternalStaff
    ) {
    }
}
