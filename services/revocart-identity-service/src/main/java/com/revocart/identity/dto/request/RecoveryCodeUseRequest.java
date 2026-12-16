package com.revocart.identity.dto.request;

import jakarta.validation.constraints.NotBlank;

public record RecoveryCodeUseRequest(
        @NotBlank String code) {
}