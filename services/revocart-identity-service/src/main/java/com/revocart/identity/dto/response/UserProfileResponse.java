package com.revocart.identity.dto.response;

import com.revocart.identity.entity.AccountStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record UserProfileResponse(
        UUID userId,
        String fullName,
        String email,
        String phone,
        AccountStatus accountStatus,
        boolean isInternalStaff,
        List<String> roles,
        List<PermissionGrantResponse> permissions,
        Instant createdAt
) {
    public record PermissionGrantResponse(
            String code,
            UUID locationScope
    ) {
    }
}
