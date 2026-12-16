package com.revocart.identity.dto.response;

public record MfaSetupResponse(
        String secret,
        String provisioningUri,
        java.util.List<String> recoveryCodes) {
}