package com.revocart.identity.service;

import com.revocart.identity.repository.GroupPermissionRepository;
import com.revocart.identity.repository.PermissionGroupRepository;
import com.revocart.identity.repository.PermissionRepository;
import com.revocart.identity.repository.RolePermissionRepository;
import com.revocart.identity.repository.UserAccountRepository;
import com.revocart.identity.repository.UserPermissionGroupRepository;
import com.revocart.identity.repository.UserPermissionRepository;
import com.revocart.identity.entity.Permission;
import com.revocart.identity.entity.PermissionGroup;
import com.revocart.identity.entity.Role;
import com.revocart.identity.entity.UserRole;
import com.revocart.identity.exception.IdentityException;
import com.revocart.identity.security.PublicRole;
import com.revocart.identity.repository.UserRoleRepository;
import org.springframework.http.HttpStatus;
import com.revocart.identity.service.impl.PermissionGroupServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PermissionGroupServiceImplTest {

    @Mock
    private PermissionGroupRepository groupRepository;
    @Mock
    private GroupPermissionRepository groupPermissionRepository;
    @Mock
    private UserPermissionGroupRepository userGroupRepository;
    @Mock
    private PermissionRepository permissionRepository;
    @Mock
    private UserPermissionRepository userPermissionRepository;
    @Mock
    private UserRoleRepository userRoleRepository;
    @Mock
    private RolePermissionRepository rolePermissionRepository;
    @Mock
    private StringRedisTemplate redis;
    @Mock
    private ValueOperations<String, String> valueOperations;
    @Mock
    private UserAccountRepository userAccountRepository;
    @Mock
    private com.revocart.identity.repository.IdentityAuditLogRepository auditLogRepository;

    private PermissionGroupServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new PermissionGroupServiceImpl(
                groupRepository,
                groupPermissionRepository,
                userGroupRepository,
                permissionRepository,
                userPermissionRepository,
                userRoleRepository,
                rolePermissionRepository,
                redis,
                userAccountRepository,
                auditLogRepository
        );
    }

    @Test
    void invalidationDeletesEffectivePermissionCacheKey() {
        UUID userId = UUID.randomUUID();

        service.invalidateEffectivePermissions(userId);

        verify(redis).delete("perm:effective:" + userId);
    }

    @Test
    void invalidationIgnoresNullUser() {
        service.invalidateEffectivePermissions(null);

        verify(redis, never()).delete(anyString());
    }

    @Test
    void buyerCannotBeAssignedPermissionGroup() {
        UUID userId = UUID.randomUUID();
        Role buyerRole = new Role();
        buyerRole.setId(UUID.randomUUID());
        buyerRole.setCode(PublicRole.BUYER);
        UserRole assignment = new UserRole();
        assignment.setUserId(userId);
        assignment.setRoleId(buyerRole.getId());
        assignment.setRole(buyerRole);
        when(userRoleRepository.findByUserIdWithRole(userId)).thenReturn(List.of(assignment));

        assertThatThrownBy(() -> service.assignGroupToUser(userId, UUID.randomUUID(), UUID.randomUUID()))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("BUYER_PERMISSION_NOT_ALLOWED");
                });

        verify(userGroupRepository, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void superAdminReceivesAllPermissionsFromCatalogue() {
        when(redis.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(anyString())).thenReturn(null);
        UUID userId = UUID.randomUUID();
        UUID groupId = UUID.randomUUID();
        PermissionGroup group = new PermissionGroup();
        group.setId(groupId);
        group.setCode("SUPER_ADMIN");
        when(userGroupRepository.findGroupIdsByUserId(userId)).thenReturn(List.of(groupId));
        when(groupRepository.findById(groupId)).thenReturn(java.util.Optional.of(group));

        Permission first = new Permission();
        first.setId(UUID.randomUUID());
        first.setCode("ORDER_READ");
        Permission second = new Permission();
        second.setId(UUID.randomUUID());
        second.setCode("CATALOG_PUBLISH");
        when(permissionRepository.findAll()).thenReturn(List.of(first, second));

        List<String> result = service.effectivePermissions(userId);

        assertThat(result).containsExactly("CATALOG_PUBLISH", "ORDER_READ");
    }

    @Test
    void ensureSuperAdminGroupDoesNotFlagFirstRun() {
        UUID groupId = UUID.randomUUID();
        PermissionGroup group = new PermissionGroup();
        group.setId(groupId);
        group.setCode("SUPER_ADMIN");
        when(groupRepository.findByCode("SUPER_ADMIN")).thenReturn(java.util.Optional.of(group));
        when(permissionRepository.findAll()).thenReturn(List.of());
        when(userGroupRepository.findUserIdsByGroupId(groupId)).thenReturn(List.of());

        assertThat(service.ensureSuperAdminGroup()).isFalse();
    }

    @Test
    void ensureSuperAdminGroupDetectsCatalogueVersionChange() {
        UUID groupId = UUID.randomUUID();
        PermissionGroup group = new PermissionGroup();
        group.setId(groupId);
        group.setCode("SUPER_ADMIN");
        group.setCatalogueVersion("previous-version");
        when(groupRepository.findByCode("SUPER_ADMIN")).thenReturn(java.util.Optional.of(group));
        when(permissionRepository.findAll()).thenReturn(List.of());
        when(userGroupRepository.findUserIdsByGroupId(groupId)).thenReturn(List.of());

        assertThat(service.ensureSuperAdminGroup()).isTrue();
    }

    @Test
    void ensureSuperAdminGroupInvalidatesMemberCaches() {
        UUID groupId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        PermissionGroup group = new PermissionGroup();
        group.setId(groupId);
        group.setCode("SUPER_ADMIN");
        when(groupRepository.findByCode("SUPER_ADMIN")).thenReturn(java.util.Optional.of(group));
        when(permissionRepository.findAll()).thenReturn(List.of());
        when(userGroupRepository.findUserIdsByGroupId(groupId)).thenReturn(List.of(userId));

        service.ensureSuperAdminGroup();

        verify(redis).delete("perm:effective:" + userId);
    }

    @Test
    void invalidationDoesNotFailWhenRedisIsUnavailable() {
        UUID userId = UUID.randomUUID();
        doThrow(new RuntimeException("redis down")).when(redis).delete(anyString());

        assertThatCode(() -> service.invalidateEffectivePermissions(userId)).doesNotThrowAnyException();
    }
}
