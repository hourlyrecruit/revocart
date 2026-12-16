package com.revocart.identity.dto.request;

import jakarta.validation.constraints.NotBlank;

public record MfaDisableRequest(
        @NotBlank String password) {
}