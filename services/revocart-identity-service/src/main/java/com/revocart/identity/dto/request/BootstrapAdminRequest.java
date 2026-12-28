package com.revocart.identity.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Internal input for the one-time administrator bootstrap command.
 * Values come from the operator's environment, never from an HTTP request.
 */
@Schema(description = "Internal input for the one-time administrator bootstrap command.")
public record BootstrapAdminRequest(
        @Schema(description = "Administrator email address.") String email,
        @Schema(description = "Administrator password.") String password,
        @Schema(description = "Administrator full name.") String fullName
) {
}
