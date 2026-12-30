package com.revocart.identity.service;

import com.revocart.identity.dto.request.CreateStaffUserRequest;
import com.revocart.identity.dto.request.UpdateUserPermissionsRequest;
import com.revocart.identity.dto.request.UpdateUserStatusRequest;
import com.revocart.identity.dto.response.UserProfileResponse;
import com.revocart.identity.entity.AccountStatus;
import com.revocart.identity.entity.Permission;
import com.revocart.identity.entity.Role;
import com.revocart.identity.entity.UserAccount;
import com.revocart.identity.entity.UserPermission;
import com.revocart.identity.event.producer.OutboxService;
import com.revocart.identity.exception.IdentityException;
import com.revocart.identity.mapper.IdentityMapper;
import com.revocart.identity.repository.IdentityAuditLogRepository;
import com.revocart.identity.repository.PermissionRepository;
import com.revocart.identity.repository.RefreshSessionRepository;
import com.revocart.identity.repository.RoleRepository;
import com.revocart.identity.repository.UserAccountRepository;
import com.revocart.identity.repository.UserPermissionRepository;
import com.revocart.identity.repository.UserRoleRepository;
import com.revocart.identity.security.PublicRole;
import com.revocart.identity.service.impl.AdminIdentityServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AdminIdentityServiceImplTest {

    @Mock
    private UserAccountRepository userAccountRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private UserRoleRepository userRoleRepository;
    @Mock
    private PermissionRepository permissionRepository;
    @Mock
    private UserPermissionRepository userPermissionRepository;
    @Mock
    private RefreshSessionRepository refreshSessionRepository;
    @Mock
    private IdentityAuditLogRepository auditLogRepository;
    @Mock
    private OutboxService outboxService;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private IdentityMapper identityMapper;
    @Mock
    private AdminLockoutGuard adminLockoutGuard;
    @Mock
    private IdentityAuditRecorder identityAuditRecorder;
    @Mock
    private PermissionGroupService permissionGroupService;

    private AdminIdentityServiceImpl adminService;
    private final UUID adminId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        adminService = new AdminIdentityServiceImpl(
                userAccountRepository,
                roleRepository,
                userRoleRepository,
                permissionRepository,
                userPermissionRepository,
                refreshSessionRepository,
                auditLogRepository,
                outboxService,
                passwordEncoder,
                identityMapper,
                adminLockoutGuard,
                identityAuditRecorder,
                null,
                permissionGroupService
        );

        when(adminLockoutGuard.activeAdministratorCanManagePermissions()).thenReturn(true);
        when(permissionGroupService.isSuperAdmin(eq(adminId))).thenReturn(true);
        when(userAccountRepository.save(any(UserAccount.class))).thenAnswer(invocation -> {
            UserAccount saved = invocation.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(UUID.randomUUID());
            }
            return saved;
        });
        when(identityMapper.toUserProfileResponse(any(UserAccount.class), anyList(), anyList()))
                .thenAnswer(invocation -> profileOf(invocation.getArgument(0)));
    }

    @Test
    void staffUserCreationRejectsDuplicateEmail() {
        when(userAccountRepository.existsByEmailIgnoreCase("tech@example.com")).thenReturn(true);

        assertThatThrownBy(() -> adminService.createStaffUser(adminId, new CreateStaffUserRequest(
                "Tech One", "tech@example.com", null, "TempPass!123", List.of())))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isEqualTo("IDENTITY_DUPLICATE_EMAIL_OR_PHONE");
                });

        verify(userAccountRepository, never()).save(any(UserAccount.class));
    }

    @Test
    void staffUserCreationMarksAccountInternalActiveAndPublishesEvent() {
        when(passwordEncoder.encode("TempPass!123")).thenReturn("bcrypt-hash");
        Permission permission = permission("REPAIR_DIAGNOSE");
        when(permissionRepository.findByCodeIn(List.of("REPAIR_DIAGNOSE"))).thenReturn(List.of(permission));

        UserProfileResponse response = adminService.createStaffUser(adminId, new CreateStaffUserRequest(
                "Tech One",
                "tech@example.com",
                "+919800000001",
                "TempPass!123",
                List.of(new CreateStaffUserRequest.PermissionGrantItem("REPAIR_DIAGNOSE", null))
        ));

        ArgumentCaptor<UserAccount> userCaptor = ArgumentCaptor.forClass(UserAccount.class);
        verify(userAccountRepository).save(userCaptor.capture());
        UserAccount saved = userCaptor.getValue();
        assertThat(saved.isInternalStaff()).isTrue();
        assertThat(saved.getAccountStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(saved.getPasswordHash()).isEqualTo("bcrypt-hash");

        ArgumentCaptor<UserPermission> grantCaptor = ArgumentCaptor.forClass(UserPermission.class);
        verify(userPermissionRepository).save(grantCaptor.capture());
        assertThat(grantCaptor.getValue().getPermissionId()).isEqualTo(permission.getId());
        assertThat(grantCaptor.getValue().getAssignedBy()).isEqualTo(adminId);

        verify(outboxService).enqueue(eq(OutboxService.TOPIC_ACCOUNT_STATUS), eq("UserAccountRegistered"),
                anyString(), anyMap());
        assertThat(response.isInternalStaff()).isTrue();
    }

    @Test
    void unknownPermissionCodeIsRejected() {
        when(passwordEncoder.encode(anyString())).thenReturn("bcrypt-hash");
        when(permissionRepository.findByCodeIn(List.of("UNKNOWN_PERMISSION"))).thenReturn(List.of());

        assertThatThrownBy(() -> adminService.createStaffUser(adminId, new CreateStaffUserRequest(
                "Tech One", "tech@example.com", null, "TempPass!123",
                List.of(new CreateStaffUserRequest.PermissionGrantItem("UNKNOWN_PERMISSION", null)))))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("PERMISSION_NOT_FOUND");
                });
    }

    @Test
    void deactivatedUserCannotBeReactivated() {
        UserAccount user = user(AccountStatus.DEACTIVATED);
        when(userAccountRepository.findById(user.getId())).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> adminService.updateUserStatus(adminId, user.getId(),
                new UpdateUserStatusRequest(AccountStatus.ACTIVE, "rehire")))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isEqualTo("IDENTITY_INVALID_STATE_TRANSITION");
                });

        verify(refreshSessionRepository, never()).revokeAllForUser(any(), any());
    }

    @Test
    void suspensionBumpsTokenVersionRevokesSessionsAndPublishesStatusEvent() {
        UserAccount user = user(AccountStatus.ACTIVE);
        when(userAccountRepository.findById(user.getId())).thenReturn(Optional.of(user));

        adminService.updateUserStatus(adminId, user.getId(),
                new UpdateUserStatusRequest(AccountStatus.SUSPENDED, "security review"));

        assertThat(user.getAccountStatus()).isEqualTo(AccountStatus.SUSPENDED);
        assertThat(user.getTokenVersion()).isEqualTo(1);
        verify(refreshSessionRepository).revokeAllForUser(eq(user.getId()), any(Instant.class));
        verify(outboxService).enqueue(eq(OutboxService.TOPIC_ACCOUNT_STATUS), eq("UserAccountStatusChanged"),
                eq(user.getId().toString()), anyMap());
        verify(auditLogRepository).save(any());
    }

    @Test
    void permissionUpdateReplacesRolesBumpsTokenVersionAndRevokesSessions() {
        UserAccount user = user(AccountStatus.ACTIVE);
        when(userAccountRepository.findById(user.getId())).thenReturn(Optional.of(user));
        Role adminRole = new Role();
        adminRole.setId(UUID.randomUUID());
        adminRole.setCode(PublicRole.ADMIN);
        when(roleRepository.findByCode(PublicRole.ADMIN)).thenReturn(Optional.of(adminRole));
        Permission permission = permission("ORDER_READ");
        when(permissionRepository.findByCodeIn(List.of("ORDER_READ"))).thenReturn(List.of(permission));

        adminService.updateUserPermissions(adminId, user.getId(), new UpdateUserPermissionsRequest(
                List.of(PublicRole.ADMIN),
                List.of(new CreateStaffUserRequest.PermissionGrantItem("ORDER_READ", null))
        ));

        verify(userRoleRepository).deleteByUserId(user.getId());
        verify(userRoleRepository).save(any());
        verify(userPermissionRepository).deleteByUserId(user.getId());
        verify(userPermissionRepository).save(any(UserPermission.class));
        assertThat(user.getTokenVersion()).isEqualTo(1);
        verify(refreshSessionRepository).revokeAllForUser(eq(user.getId()), any(Instant.class));
        verify(permissionGroupService).invalidateEffectivePermissions(user.getId());
        verify(outboxService).enqueue(eq(OutboxService.TOPIC_ACCOUNT_STATUS), eq("UserPermissionsChanged"),
                eq(user.getId().toString()), anyMap());
    }

    @Test
    void permissionChangeThatWouldLockOutAdministratorsIsRejected() {
        UserAccount user = user(AccountStatus.ACTIVE);
        when(userAccountRepository.findById(user.getId())).thenReturn(Optional.of(user));
        Role adminRole = new Role();
        adminRole.setId(UUID.randomUUID());
        adminRole.setCode(PublicRole.ADMIN);
        when(roleRepository.findByCode(PublicRole.ADMIN)).thenReturn(Optional.of(adminRole));
        when(adminLockoutGuard.activeAdministratorCanManagePermissions()).thenReturn(false);

        assertThatThrownBy(() -> adminService.updateUserPermissions(adminId, user.getId(),
                new UpdateUserPermissionsRequest(List.of(PublicRole.ADMIN), List.of())))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isEqualTo("IDENTITY_ADMIN_LOCKOUT_PREVENTED");
                });

        verify(identityAuditRecorder).recordRejected(eq(adminId), eq(user.getId()),
                eq("USER_PERMISSIONS_UPDATE_REJECTED"), anyMap());
        verify(adminLockoutGuard).lockPermissionManagement();
        verify(permissionGroupService, never()).invalidateEffectivePermissions(any());
        verify(userAccountRepository, never()).save(any(UserAccount.class));
    }

    @Test
    void suspendingTheLastAdministratorWithManagementIsRejected() {
        UserAccount user = user(AccountStatus.ACTIVE);
        when(userAccountRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(adminLockoutGuard.activeAdministratorCanManagePermissions()).thenReturn(false);

        assertThatThrownBy(() -> adminService.updateUserStatus(adminId, user.getId(),
                new UpdateUserStatusRequest(AccountStatus.SUSPENDED, "cleanup")))
                .isInstanceOfSatisfying(IdentityException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("IDENTITY_ADMIN_LOCKOUT_PREVENTED"));

        verify(identityAuditRecorder).recordRejected(eq(adminId), eq(user.getId()),
                eq("USER_STATUS_UPDATE_REJECTED"), anyMap());
    }

    @Test
    void adminCannotGrantPermissionsToBuyer() {
        UserAccount user = user(AccountStatus.ACTIVE);
        when(userAccountRepository.findById(user.getId())).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> adminService.updateUserPermissions(adminId, user.getId(),
                new UpdateUserPermissionsRequest(
                        List.of(PublicRole.BUYER),
                        List.of(new CreateStaffUserRequest.PermissionGrantItem("ORDER_READ", null)))))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("BUYER_PERMISSION_NOT_ALLOWED");
                });

        verify(userPermissionRepository, never()).save(any(UserPermission.class));
    }

    @Test
    void adminCannotGrantPermissionsToThemselves() {
        when(permissionGroupService.isSuperAdmin(adminId)).thenReturn(false);
        when(permissionGroupService.effectivePermissions(adminId)).thenReturn(List.of("ORDER_READ"));
        UserAccount user = user(AccountStatus.ACTIVE);
        user.setId(adminId);
        when(userAccountRepository.findById(adminId)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> adminService.updateUserPermissions(adminId, adminId,
                new UpdateUserPermissionsRequest(List.of(PublicRole.BUYER),
                        List.of(new CreateStaffUserRequest.PermissionGrantItem("ORDER_READ", null)))))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("FORBIDDEN");
                });
    }

    @Test
    void adminCannotDelegateIdentityPermission() {
        UserAccount user = user(AccountStatus.ACTIVE);
        when(userAccountRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(permissionGroupService.isSuperAdmin(adminId)).thenReturn(false);
        when(permissionGroupService.effectivePermissions(adminId)).thenReturn(List.of("IDENTITY_PERM_MANAGE", "ORDER_READ"));

        assertThatThrownBy(() -> adminService.updateUserPermissions(adminId, user.getId(),
                new UpdateUserPermissionsRequest(List.of(PublicRole.BUYER),
                        List.of(new CreateStaffUserRequest.PermissionGrantItem("IDENTITY_STAFF_CREATE", null)))))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("FORBIDDEN");
                });
    }

    @Test
    void adminCannotAssignAdminRole() {
        UserAccount user = user(AccountStatus.ACTIVE);
        when(userAccountRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(permissionGroupService.isSuperAdmin(adminId)).thenReturn(false);
        when(permissionGroupService.effectivePermissions(adminId)).thenReturn(List.of("ORDER_READ"));

        assertThatThrownBy(() -> adminService.updateUserPermissions(adminId, user.getId(),
                new UpdateUserPermissionsRequest(List.of(PublicRole.ADMIN), List.of())))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("FORBIDDEN");
                });
    }

    @Test
    void superAdminCanInvalidateSuperAdminSessions() {
        UUID superUserId = UUID.randomUUID();
        UserAccount superUser = user(AccountStatus.ACTIVE);
        superUser.setId(superUserId);
        when(permissionGroupService.findSuperAdminUserIds()).thenReturn(List.of(superUserId));
        when(userAccountRepository.findById(superUserId)).thenReturn(Optional.of(superUser));

        adminService.invalidateSuperAdminSessions(adminId, "rotation");

        assertThat(superUser.getTokenVersion()).isEqualTo(1);
        verify(refreshSessionRepository).revokeAllForUser(eq(superUserId), any(Instant.class));
        verify(permissionGroupService).invalidateEffectivePermissions(superUserId);
        verify(auditLogRepository).save(any());
    }

    @Test
    void nonSuperAdminCannotInvalidateSuperAdminSessions() {
        when(permissionGroupService.isSuperAdmin(adminId)).thenReturn(false);

        assertThatThrownBy(() -> adminService.invalidateSuperAdminSessions(adminId, "rotation"))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("FORBIDDEN");
                });
    }

    private UserAccount user(AccountStatus status) {
        UserAccount user = new UserAccount();
        user.setId(UUID.randomUUID());
        user.setFullName("Staff One");
        user.setEmail("staff@example.com");
        user.setPasswordHash("stored-hash");
        user.setAccountStatus(status);
        user.setInternalStaff(true);
        return user;
    }

    private Permission permission(String code) {
        Permission permission = new Permission();
        permission.setId(UUID.randomUUID());
        permission.setCode(code);
        permission.setModuleScope("M01");
        return permission;
    }

    private UserProfileResponse profileOf(UserAccount user) {
        return new UserProfileResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                user.getAccountStatus(),
                user.isInternalStaff(),
                List.of(),
                List.of(),
                user.getCreatedAt()
        );
    }
}
