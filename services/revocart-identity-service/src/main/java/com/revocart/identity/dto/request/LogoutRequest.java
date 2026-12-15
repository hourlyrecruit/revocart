package com.revocart.identity.dto.request;

public record LogoutRequest(
        String refreshToken,
        boolean revokeAllSessions
) {
}
