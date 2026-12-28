package com.revocart.identity.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

@Schema(description = "Response after an OTP request.")
public record OtpRequestResponse(
        @Schema(description = "Email address or phone number that received the OTP.") String target,
        @Schema(description = "OTP expiry time.") Instant expiresAt,
        @Schema(description = "Response message.") String message,
        @Schema(description = "Development-only OTP code, if enabled.") String devCode
) {
}
