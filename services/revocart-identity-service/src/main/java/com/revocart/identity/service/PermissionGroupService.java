package com.revocart.identity.service;

import com.revocart.identity.dto.response.PermissionResponse;

import java.util.List;
import java.util.UUID;

public interface PermissionGroupService {

    PermissionGroupView createGroup(String code, String name, String description);

    PermissionGroupView getGroup(UUID id);

    List<PermissionGroupView> listGroups();

    PermissionGroupView updateGroup(UUID id, String name, String description);

    void deleteGroup(UUID id);

    void assignPermissions(UUID groupId, java.util.Collection<String> permissionCodes);

    void assignGroupToUser(UUID userId, UUID groupId, UUID actorId);

    void removeGroupFromUser(UUID userId, UUID groupId);

    List<String> effectivePermissions(UUID userId);

    void invalidateEffectivePermissions(UUID userId);

    boolean isSuperAdmin(UUID userId);

    List<UUID> findSuperAdminUserIds();

    boolean ensureSuperAdminGroup();

    String getPermissionCatalogueVersion();

    List<PermissionResponse> listPermissions();

    record PermissionGroupView(UUID id, String code, String name, String description) {
    }
}
