package com.revocart.identity.dto.request;

/**
 * Internal input for the one-time administrator bootstrap command.
 * Values come from the operator's environment, never from an HTTP request.
 */
public record BootstrapAdminRequest(
        String email,
        String password,
        String fullName
) {
}
