package com.revocart.identity.repository;

import com.revocart.identity.entity.RefreshSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface RefreshSessionRepository extends JpaRepository<RefreshSession, UUID> {

    Optional<RefreshSession> findByTokenHash(String tokenHash);

    @Modifying
    @Query("UPDATE RefreshSession rs SET rs.revoked = true, rs.revokedAt = :now WHERE rs.familyId = :familyId AND rs.revoked = false")
    int revokeFamily(UUID familyId, Instant now);

    @Modifying
    @Query("UPDATE RefreshSession rs SET rs.revoked = true, rs.revokedAt = :now WHERE rs.userId = :userId AND rs.revoked = false")
    int revokeAllForUser(UUID userId, Instant now);

    @Modifying
    @Query("UPDATE RefreshSession rs SET rs.revoked = true, rs.revokedAt = :now WHERE rs.revoked = false "
            + "AND rs.userId IN (SELECT ur.userId FROM UserRole ur WHERE ur.roleId = :roleId)")
    int revokeAllForRole(UUID roleId, Instant now);
}
