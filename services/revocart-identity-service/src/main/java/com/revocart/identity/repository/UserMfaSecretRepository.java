package com.revocart.identity.repository;

import com.revocart.identity.entity.UserMfaSecret;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface UserMfaSecretRepository extends JpaRepository<UserMfaSecret, UUID> {
}