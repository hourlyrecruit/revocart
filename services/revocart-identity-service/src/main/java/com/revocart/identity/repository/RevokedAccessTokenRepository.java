package com.revocart.identity.repository;

import com.revocart.identity.entity.RevokedAccessToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;

public interface RevokedAccessTokenRepository extends JpaRepository<RevokedAccessToken, String> {

    boolean existsByJtiAndExpiresAtAfter(String jti, Instant now);

    List<RevokedAccessToken> findTop1000ByExpiresAtBeforeOrderByExpiresAtAsc(Instant cutoff);

    @Modifying
    @Query(value = "INSERT INTO revoked_access_tokens (jti, user_id, expires_at, revoked_at) "
            + "VALUES (:jti, :userId, :expiresAt, NOW()) ON CONFLICT (jti) DO NOTHING", nativeQuery = true)
    int insertIfAbsent(String jti, java.util.UUID userId, Instant expiresAt);
}