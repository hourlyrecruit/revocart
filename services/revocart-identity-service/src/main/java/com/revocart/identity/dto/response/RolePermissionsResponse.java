package com.revocart.identity.dto.response;

import com.revocart.identity.security.PublicRole;

import java.util.List;

public record RolePermissionsResponse(
        PublicRole role,
        List<String> permissions
) {
}
