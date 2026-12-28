package com.revocart.identity.repository;

import com.revocart.identity.entity.GroupPermission;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface GroupPermissionRepository extends JpaRepository<GroupPermission, GroupPermission.GroupPermissionId> {

    @Query("SELECT gp FROM GroupPermission gp JOIN FETCH gp.permission WHERE gp.groupId = :groupId")
    List<GroupPermission> findByGroupIdWithPermission(UUID groupId);

    @Query("SELECT DISTINCT gp.permission.code FROM GroupPermission gp WHERE gp.groupId IN :groupIds")
    List<String> findPermissionCodesByGroupIds(Collection<UUID> groupIds);

    void deleteByGroupId(UUID groupId);

    @Query("SELECT COUNT(gp) FROM GroupPermission gp WHERE gp.groupId = :groupId")
    long countByGroupId(UUID groupId);
}
