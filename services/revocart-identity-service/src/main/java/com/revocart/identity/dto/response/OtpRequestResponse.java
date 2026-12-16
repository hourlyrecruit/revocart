package com.revocart.identity.dto.response;

import java.time.Instant;

public record OtpRequestResponse(
        String target,
        Instant expiresAt,
        String message,
        String devCode
) {
}
