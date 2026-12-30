package com.revocart.identity.service;

import com.revocart.identity.entity.Permission;
import com.revocart.identity.entity.Role;
import com.revocart.identity.entity.RolePermission;
import com.revocart.identity.exception.IdentityException;
import com.revocart.identity.repository.IdentityAuditLogRepository;
import com.revocart.identity.repository.PermissionRepository;
import com.revocart.identity.repository.RefreshSessionRepository;
import com.revocart.identity.repository.RolePermissionRepository;
import com.revocart.identity.repository.RoleRepository;
import com.revocart.identity.repository.UserAccountRepository;
import com.revocart.identity.security.PublicRole;
import com.revocart.identity.service.impl.RolePermissionServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RolePermissionServiceImplTest {

    @Mock
    private RoleRepository roleRepository;
    @Mock
    private PermissionRepository permissionRepository;
    @Mock
    private RolePermissionRepository rolePermissionRepository;
    @Mock
    private UserAccountRepository userAccountRepository;
    @Mock
    private RefreshSessionRepository refreshSessionRepository;
    @Mock
    private IdentityAuditLogRepository auditLogRepository;
    @Mock
    private AdminLockoutGuard adminLockoutGuard;
    @Mock
    private IdentityAuditRecorder identityAuditRecorder;
    @Mock
    private PermissionGroupService permissionGroupService;

    private RolePermissionServiceImpl service;
    private final Role adminRole = role(PublicRole.ADMIN);

    @BeforeEach
    void setUp() {
        service = new RolePermissionServiceImpl(
                roleRepository,
                permissionRepository,
                rolePermissionRepository,
                userAccountRepository,
                refreshSessionRepository,
                auditLogRepository,
                adminLockoutGuard,
                identityAuditRecorder,
                null,
                permissionGroupService
        );
        when(adminLockoutGuard.activeAdministratorCanManagePermissions()).thenReturn(true);
        when(permissionGroupService.isSuperAdmin(any())).thenReturn(true);
        when(roleRepository.findByCode(PublicRole.ADMIN)).thenReturn(Optional.of(adminRole));
        when(rolePermissionRepository.findByRoleIdWithPermission(adminRole.getId()))
                .thenReturn(List.of(mapping(adminRole.getId(), permission("IDENTITY_STAFF_CREATE"))));
    }

    @Test
    void permissionsAreReturnedSortedForTheRole() {
        when(rolePermissionRepository.findByRoleIdWithPermission(adminRole.getId())).thenReturn(List.of(
                mapping(adminRole.getId(), permission("IDENTITY_USER_STATUS")),
                mapping(adminRole.getId(), permission("IDENTITY_STAFF_CREATE"))
        ));

        var response = service.getPermissions(PublicRole.ADMIN);

        assertThat(response.role()).isEqualTo(PublicRole.ADMIN);
        assertThat(response.permissions())
                .containsExactly("IDENTITY_STAFF_CREATE", "IDENTITY_USER_STATUS");
    }

    @Test
    void unknownPermissionCodeIsRejectedWithoutChangingMappings() {
        when(permissionRepository.findByCodeIn(anyCollection())).thenReturn(List.of());

        assertThatThrownBy(() -> service.replacePermissions(
                UUID.randomUUID(), PublicRole.ADMIN, List.of("NOT_A_REAL_PERMISSION")))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("PERMISSION_NOT_FOUND");
                });

        verify(rolePermissionRepository, never()).deleteByRoleId(any());
        verify(rolePermissionRepository, never()).save(any());
    }

    @Test
    void unknownRoleIsReportedAsNotFound() {
        when(roleRepository.findByCode(PublicRole.BUYER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getPermissions(PublicRole.BUYER))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(ex.getCode()).isEqualTo("IDENTITY_ROLE_NOT_FOUND");
                });
    }

    @Test
    void replacementDeduplicatesCodesInvalidatesSessionsAndAudits() {
        Permission permission = permission("IDENTITY_STAFF_CREATE");
        UUID firstUserId = UUID.randomUUID();
        UUID secondUserId = UUID.randomUUID();
        when(permissionRepository.findByCodeIn(anyCollection())).thenReturn(List.of(permission));
        when(userAccountRepository.findUserIdsByRoleId(adminRole.getId()))
                .thenReturn(List.of(firstUserId, secondUserId));
        when(userAccountRepository.incrementTokenVersionForRole(adminRole.getId())).thenReturn(2);

        service.replacePermissions(UUID.randomUUID(), PublicRole.ADMIN,
                List.of("IDENTITY_STAFF_CREATE", "IDENTITY_STAFF_CREATE"));

        verify(rolePermissionRepository).deleteByRoleId(adminRole.getId());
        ArgumentCaptor<RolePermission> captor = ArgumentCaptor.forClass(RolePermission.class);
        verify(rolePermissionRepository, times(1)).save(captor.capture());
        assertThat(captor.getValue().getPermissionId()).isEqualTo(permission.getId());

        verify(userAccountRepository).incrementTokenVersionForRole(adminRole.getId());
        verify(refreshSessionRepository).revokeAllForRole(eq(adminRole.getId()), any(Instant.class));
        verify(permissionGroupService).invalidateEffectivePermissions(firstUserId);
        verify(permissionGroupService).invalidateEffectivePermissions(secondUserId);
        verify(auditLogRepository).save(any());
    }

    @Test
    void changeThatWouldLeaveNoAdministratorWithManagementIsRejectedAndAudited() {
        when(permissionRepository.findByCodeIn(anyCollection())).thenReturn(List.of());
        when(adminLockoutGuard.activeAdministratorCanManagePermissions()).thenReturn(false);
        UUID actorId = UUID.randomUUID();

        assertThatThrownBy(() -> service.replacePermissions(actorId, PublicRole.ADMIN, List.of()))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isEqualTo("IDENTITY_ADMIN_LOCKOUT_PREVENTED");
                });

        verify(adminLockoutGuard).lockPermissionManagement();
        verify(identityAuditRecorder).recordRejected(eq(actorId), eq(null),
                eq("ROLE_PERMISSIONS_UPDATE_REJECTED"), anyMap());
        verify(userAccountRepository, never()).incrementTokenVersionForRole(any());
    }

    @Test
    void buyerRoleCannotReceiveAdminOrStaffPermissions() {
        Role buyerRole = role(PublicRole.BUYER);
        when(roleRepository.findByCode(PublicRole.BUYER)).thenReturn(Optional.of(buyerRole));

        assertThatThrownBy(() -> service.replacePermissions(UUID.randomUUID(), PublicRole.BUYER,
                List.of("SUPPORT_ESCALATE")))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("BUYER_PERMISSION_NOT_ALLOWED");
                });

        verify(rolePermissionRepository, never()).deleteByRoleId(any());
        verify(rolePermissionRepository, never()).save(any());
    }

    @Test
    void nonSuperAdminCannotModifyRolePermissions() {
        when(permissionGroupService.isSuperAdmin(any())).thenReturn(false);

        assertThatThrownBy(() -> service.replacePermissions(UUID.randomUUID(), PublicRole.ADMIN, List.of("IDENTITY_STAFF_CREATE")))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("FORBIDDEN");
                });
    }

    private Role role(PublicRole code) {
        Role role = new Role();
        role.setId(UUID.randomUUID());
        role.setCode(code);
        return role;
    }

    private Permission permission(String code) {
        Permission permission = new Permission();
        permission.setId(UUID.randomUUID());
        permission.setCode(code);
        permission.setModuleScope("M01");
        return permission;
    }

    private RolePermission mapping(UUID roleId, Permission permission) {
        RolePermission mapping = new RolePermission();
        mapping.setRoleId(roleId);
        mapping.setPermissionId(permission.getId());
        ReflectionTestUtils.setField(mapping, "permission", permission);
        return mapping;
    }
}
