package com.revocart.identity.service;

import com.revocart.identity.repository.GroupPermissionRepository;
import com.revocart.identity.repository.PermissionGroupRepository;
import com.revocart.identity.repository.PermissionRepository;
import com.revocart.identity.repository.RolePermissionRepository;
import com.revocart.identity.repository.UserAccountRepository;
import com.revocart.identity.repository.UserPermissionGroupRepository;
import com.revocart.identity.repository.UserPermissionRepository;
import com.revocart.identity.repository.UserRoleRepository;
import com.revocart.identity.service.impl.PermissionGroupServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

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
    private UserAccountRepository userAccountRepository;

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
                userAccountRepository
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
    void invalidationDoesNotFailWhenRedisIsUnavailable() {
        UUID userId = UUID.randomUUID();
        doThrow(new RuntimeException("redis down")).when(redis).delete(anyString());

        assertThatCode(() -> service.invalidateEffectivePermissions(userId)).doesNotThrowAnyException();
    }
}
