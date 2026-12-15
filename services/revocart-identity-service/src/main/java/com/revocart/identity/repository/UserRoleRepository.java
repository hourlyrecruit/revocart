package com.revocart.identity.repository;

import com.revocart.identity.entity.UserRole;
import com.revocart.identity.security.PublicRole;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface UserRoleRepository extends JpaRepository<UserRole, UserRole.UserRoleId> {

    @Query("SELECT ur FROM UserRole ur JOIN FETCH ur.role WHERE ur.userId = :userId")
    List<UserRole> findByUserIdWithRole(UUID userId);

    void deleteByUserId(UUID userId);

    @Query("SELECT COUNT(ur) > 0 FROM UserRole ur WHERE ur.role.code = :code")
    boolean existsByRoleCode(PublicRole code);
}
