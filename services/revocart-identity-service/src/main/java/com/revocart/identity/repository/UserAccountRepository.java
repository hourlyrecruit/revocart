package com.revocart.identity.repository;

import com.revocart.identity.entity.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {

    Optional<UserAccount> findByEmailIgnoreCase(String email);

    Optional<UserAccount> findByPhone(String phone);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByPhone(String phone);

    @Modifying
    @Query("UPDATE UserAccount u SET u.tokenVersion = u.tokenVersion + 1 "
            + "WHERE u.id IN (SELECT ur.userId FROM UserRole ur WHERE ur.roleId = :roleId)")
    int incrementTokenVersionForRole(@Param("roleId") UUID roleId);

    @Query("SELECT u.id FROM UserAccount u WHERE u.id IN (SELECT ur.userId FROM UserRole ur WHERE ur.roleId = :roleId)")
    java.util.List<UUID> findUserIdsByRoleId(@Param("roleId") UUID roleId);

    @Query(value = "SELECT pg_advisory_xact_lock(:lockKey)", nativeQuery = true)
    Object acquireBootstrapLock(@Param("lockKey") long lockKey);
}
