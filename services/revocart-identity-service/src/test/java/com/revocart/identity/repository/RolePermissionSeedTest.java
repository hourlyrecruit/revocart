package com.revocart.identity.repository;

import com.revocart.identity.entity.Role;
import com.revocart.identity.entity.RolePermission;
import com.revocart.identity.security.PublicRole;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@Testcontainers(disabledWithoutDocker = true)
class RolePermissionSeedTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private RolePermissionRepository rolePermissionRepository;

    @Test
    void flywaySeedsTheAdminIdentityPermissions() {
        Role admin = roleRepository.findByCode(PublicRole.ADMIN).orElseThrow();

        List<String> codes = rolePermissionRepository.findByRoleIdWithPermission(admin.getId()).stream()
                .map(mapping -> mapping.getPermission().getCode())
                .sorted()
                .toList();

        // OD-05 (V11): ADMIN role is granted all permission codes, including identity ones.
        assertThat(codes).contains(
                "IDENTITY_OUTBOX_READ",
                "IDENTITY_OUTBOX_REPLAY",
                "IDENTITY_PERM_MANAGE",
                "IDENTITY_ROLE_PERM_MANAGE",
                "IDENTITY_ROLE_PERM_READ",
                "IDENTITY_STAFF_CREATE",
                "IDENTITY_USER_STATUS"
        );
    }

    @Test
    void buyerHasNoIdentityDefaultPermissions() {
        for (PublicRole roleCode : List.of(PublicRole.BUYER)) {
            Role role = roleRepository.findByCode(roleCode).orElseThrow();
            assertThat(rolePermissionRepository.findByRoleIdWithPermission(role.getId())).isEmpty();
        }
    }

    @Test
    void mappingsHaveNoDuplicates() {
        List<RolePermission> mappings = rolePermissionRepository.findAll();

        long distinctPairs = mappings.stream()
                .map(mapping -> mapping.getRoleId() + ":" + mapping.getPermissionId())
                .distinct()
                .count();

        assertThat(distinctPairs).isEqualTo(mappings.size());
    }
}
