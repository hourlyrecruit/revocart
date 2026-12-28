package com.revocart.identity.service;

import com.revocart.identity.dto.response.PermissionResponse;
import com.revocart.identity.dto.response.RolePermissionsResponse;
import com.revocart.identity.security.PublicRole;

import java.util.List;
import java.util.UUID;

public interface RolePermissionService {

    RolePermissionsResponse getPermissions(PublicRole roleCode);

    RolePermissionsResponse replacePermissions(UUID actorId, PublicRole roleCode, List<String> permissionCodes);

    List<PermissionResponse> listPermissions();
}
