package com.revocart.identity.dto.response;

import com.revocart.identity.entity.AccountStatus;

import java.util.List;
import java.util.UUID;

public record RegisterResponse(
        UUID userId,
        AccountStatus accountStatus,
        List<String> roles,
        String message
) {
}
