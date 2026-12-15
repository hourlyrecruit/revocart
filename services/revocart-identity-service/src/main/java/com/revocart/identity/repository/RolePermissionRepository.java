package com.revocart.identity.repository;

import com.revocart.identity.entity.RolePermission;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface RolePermissionRepository extends JpaRepository<RolePermission, RolePermission.RolePermissionId> {

    @Query("SELECT rp FROM RolePermission rp JOIN FETCH rp.permission WHERE rp.roleId = :roleId")
    List<RolePermission> findByRoleIdWithPermission(UUID roleId);

    @Query("SELECT DISTINCT rp.permission.code FROM RolePermission rp WHERE rp.roleId IN :roleIds")
    List<String> findPermissionCodesByRoleIds(Collection<UUID> roleIds);

    void deleteByRoleId(UUID roleId);
}
