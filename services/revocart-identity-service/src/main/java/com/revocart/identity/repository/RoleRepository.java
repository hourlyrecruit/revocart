package com.revocart.identity.repository;

import com.revocart.identity.entity.Role;
import com.revocart.identity.security.PublicRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface RoleRepository extends JpaRepository<Role, UUID> {

    Optional<Role> findByCode(PublicRole code);
}
