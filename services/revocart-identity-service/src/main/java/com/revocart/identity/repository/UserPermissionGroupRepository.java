package com.revocart.identity.repository;

import com.revocart.identity.entity.UserPermissionGroup;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface UserPermissionGroupRepository extends JpaRepository<UserPermissionGroup, UserPermissionGroup.UserPermissionGroupId> {

    @Query("SELECT upg FROM UserPermissionGroup upg WHERE upg.userId = :userId")
    List<UserPermissionGroup> findByUserId(UUID userId);

    @Query("SELECT upg.groupId FROM UserPermissionGroup upg WHERE upg.userId = :userId")
    List<UUID> findGroupIdsByUserId(UUID userId);

    @Query("SELECT upg.userId FROM UserPermissionGroup upg WHERE upg.groupId = :groupId")
    List<UUID> findUserIdsByGroupId(UUID groupId);

    @Query("SELECT COUNT(upg) FROM UserPermissionGroup upg WHERE upg.groupId = :groupId")
    long countByGroupId(UUID groupId);

    void deleteByUserId(UUID userId);
}
