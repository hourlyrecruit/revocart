package com.revocart.identity.service;

import com.revocart.identity.dto.request.BootstrapAdminRequest;
import com.revocart.identity.entity.AccountStatus;
import com.revocart.identity.entity.IdentityAuditLog;
import com.revocart.identity.entity.Role;
import com.revocart.identity.entity.UserAccount;
import com.revocart.identity.entity.UserRole;
import com.revocart.identity.exception.BootstrapException;
import com.revocart.identity.repository.IdentityAuditLogRepository;
import com.revocart.identity.repository.RoleRepository;
import com.revocart.identity.repository.UserAccountRepository;
import com.revocart.identity.repository.UserRoleRepository;
import com.revocart.identity.security.PublicRole;
import com.revocart.identity.service.PermissionGroupService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AdminBootstrapServiceTest {

    private static final String PASSWORD = "BootstrapPass!123";

    @Mock
    private UserAccountRepository userAccountRepository;
    @Mock
    private UserRoleRepository userRoleRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private IdentityAuditLogRepository auditLogRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private PermissionGroupService permissionGroupService;

    private AdminBootstrapService service;

    @BeforeEach
    void setUp() {
        service = new AdminBootstrapService(
                userAccountRepository,
                userRoleRepository,
                roleRepository,
                auditLogRepository,
                passwordEncoder,
                permissionGroupService
        );
        when(permissionGroupService.listGroups()).thenReturn(List.of(
                new PermissionGroupService.PermissionGroupView(UUID.randomUUID(), "SUPER_ADMIN", "Super Admin", "desc")));
        org.mockito.Mockito.doNothing().when(permissionGroupService).ensureSuperAdminGroup();
        org.mockito.Mockito.doNothing().when(permissionGroupService)
                .assignGroupToUser(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
        when(userAccountRepository.save(any(UserAccount.class))).thenAnswer(invocation -> {
            UserAccount user = invocation.getArgument(0);
            if (user.getId() == null) {
                user.setId(UUID.randomUUID());
            }
            return user;
        });
        when(passwordEncoder.encode(PASSWORD)).thenReturn("bcrypt-hash");
    }

    @Test
    void missingEmailFailsBeforeTakingTheLock() {
        assertThatThrownBy(() -> service.bootstrap(new BootstrapAdminRequest(null, PASSWORD, null)))
                .isInstanceOf(BootstrapException.class)
                .hasMessageContaining("REVOCART_BOOTSTRAP_ADMIN_EMAIL");

        verify(userAccountRepository, never()).acquireBootstrapLock(anyLong());
        verify(userAccountRepository, never()).save(any());
    }

    @Test
    void invalidEmailIsRejected() {
        assertThatThrownBy(() -> service.bootstrap(
                new BootstrapAdminRequest("not-an-email", PASSWORD, null)))
                .isInstanceOf(BootstrapException.class)
                .hasMessageContaining("email is not valid");
    }

    @Test
    void shortPasswordIsRejected() {
        assertThatThrownBy(() -> service.bootstrap(
                new BootstrapAdminRequest("admin@example.com", "short", null)))
                .isInstanceOf(BootstrapException.class)
                .hasMessageContaining("between 8 and 128 characters");
    }

    @Test
    void bootstrapRefusesWhenAnAdministratorAlreadyExists() {
        when(userRoleRepository.existsByRoleCode(PublicRole.ADMIN)).thenReturn(true);

        assertThatThrownBy(() -> service.bootstrap(
                new BootstrapAdminRequest("admin@example.com", PASSWORD, null)))
                .isInstanceOf(BootstrapException.class)
                .hasMessageContaining("administrator account already exists");

        verify(userAccountRepository, never()).save(any());
        verify(auditLogRepository, never()).save(any());
    }

    @Test
    void bootstrapRefusesWhenTheEmailIsAlreadyRegistered() {
        when(userAccountRepository.existsByEmailIgnoreCase("admin@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.bootstrap(
                new BootstrapAdminRequest("Admin@Example.com", PASSWORD, null)))
                .isInstanceOf(BootstrapException.class)
                .hasMessageContaining("email already exists");

        verify(userAccountRepository, never()).save(any());
    }

    @Test
    void bootstrapCreatesActiveAdminWithHashedPasswordRoleAndAuditEntry() {
        Role adminRole = new Role();
        adminRole.setId(UUID.randomUUID());
        adminRole.setCode(PublicRole.ADMIN);
        when(roleRepository.findByCode(PublicRole.ADMIN)).thenReturn(Optional.of(adminRole));

        UUID adminId = service.bootstrap(
                new BootstrapAdminRequest(" Admin@Example.com ", PASSWORD, "Root Admin"));

        ArgumentCaptor<UserAccount> userCaptor = ArgumentCaptor.forClass(UserAccount.class);
        verify(userAccountRepository).save(userCaptor.capture());
        UserAccount saved = userCaptor.getValue();
        assertThat(saved.getId()).isEqualTo(adminId);
        assertThat(saved.getEmail()).isEqualTo("admin@example.com");
        assertThat(saved.getPasswordHash()).isEqualTo("bcrypt-hash");
        assertThat(saved.getFullName()).isEqualTo("Root Admin");
        assertThat(saved.getAccountStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(saved.isInternalStaff()).isTrue();

        verify(userAccountRepository).acquireBootstrapLock(anyLong());
        ArgumentCaptor<UserRole> roleCaptor = ArgumentCaptor.forClass(UserRole.class);
        verify(userRoleRepository).save(roleCaptor.capture());
        assertThat(roleCaptor.getValue().getRoleId()).isEqualTo(adminRole.getId());
        assertThat(roleCaptor.getValue().getUserId()).isEqualTo(adminId);

        ArgumentCaptor<IdentityAuditLog> auditCaptor = ArgumentCaptor.forClass(IdentityAuditLog.class);
        verify(auditLogRepository).save(auditCaptor.capture());
        assertThat(auditCaptor.getValue().getAction()).isEqualTo("ADMIN_BOOTSTRAPPED");
        assertThat(auditCaptor.getValue().getMetadata()).doesNotContainValue(PASSWORD);
    }

    @Test
    void bootstrapFailsWhenAdminRoleIsMissing() {
        when(roleRepository.findByCode(PublicRole.ADMIN)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.bootstrap(
                new BootstrapAdminRequest("admin@example.com", PASSWORD, null)))
                .isInstanceOf(BootstrapException.class)
                .hasMessageContaining("ADMIN role is not configured");

        verify(userAccountRepository, never()).save(any());
    }
}
