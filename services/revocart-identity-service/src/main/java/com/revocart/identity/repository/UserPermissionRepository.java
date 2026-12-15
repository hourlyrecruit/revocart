package com.revocart.identity.repository;

import com.revocart.identity.entity.UserPermission;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface UserPermissionRepository extends JpaRepository<UserPermission, UUID> {

    @Query("SELECT up FROM UserPermission up JOIN FETCH up.permission WHERE up.userId = :userId")
    List<UserPermission> findByUserIdWithPermission(UUID userId);

    void deleteByUserId(UUID userId);
}
