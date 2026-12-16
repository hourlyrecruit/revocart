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
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.regex.Pattern;

/**
 * Creates the very first administrator. It is called only by the operator-invoked
 * bootstrap command ({@code --bootstrap-admin}), never by normal startup or an HTTP endpoint.
 * A PostgreSQL advisory lock serialises concurrent attempts across instances.
 */
@Service
public class AdminBootstrapService {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapService.class);

    /** Arbitrary constant namespace for the bootstrap advisory lock. */
    private static final long BOOTSTRAP_LOCK_KEY = 524_356_001L;
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[A-Za-z]{2,}$");
    private static final String DEFAULT_FULL_NAME = "RevoCart Administrator";
    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final int MAX_PASSWORD_LENGTH = 128;

    private final UserAccountRepository userAccountRepository;
    private final UserRoleRepository userRoleRepository;
    private final RoleRepository roleRepository;
    private final IdentityAuditLogRepository auditLogRepository;
    private final PasswordEncoder passwordEncoder;
    private final PermissionGroupService permissionGroupService;

    public AdminBootstrapService(UserAccountRepository userAccountRepository,
                                 UserRoleRepository userRoleRepository,
                                 RoleRepository roleRepository,
                                 IdentityAuditLogRepository auditLogRepository,
                                 PasswordEncoder passwordEncoder,
                                 PermissionGroupService permissionGroupService) {
        this.userAccountRepository = userAccountRepository;
        this.userRoleRepository = userRoleRepository;
        this.roleRepository = roleRepository;
        this.auditLogRepository = auditLogRepository;
        this.passwordEncoder = passwordEncoder;
        this.permissionGroupService = permissionGroupService;
    }

    @Transactional
    public UUID bootstrap(BootstrapAdminRequest request) {
        String email = requireEmail(request.email());
        String password = requirePassword(request.password());
        String fullName = resolveFullName(request.fullName());

        userAccountRepository.acquireBootstrapLock(BOOTSTRAP_LOCK_KEY);

        if (userRoleRepository.existsByRoleCode(PublicRole.ADMIN)) {
            throw new BootstrapException("An administrator account already exists. Bootstrap refused.");
        }
        if (userAccountRepository.existsByEmailIgnoreCase(email)) {
            throw new BootstrapException("An account with this email already exists. Bootstrap refused.");
        }

        Role adminRole = roleRepository.findByCode(PublicRole.ADMIN)
                .orElseThrow(() -> new BootstrapException(
                        "ADMIN role is not configured. Apply the Flyway migrations before bootstrap."));

        UserAccount admin = new UserAccount();
        admin.setFullName(fullName);
        admin.setEmail(email);
        admin.setPasswordHash(passwordEncoder.encode(password));
        admin.setAccountStatus(AccountStatus.ACTIVE);
        admin.setInternalStaff(true);
        admin = userAccountRepository.save(admin);

        UserRole userRole = new UserRole();
        userRole.setUserId(admin.getId());
        userRole.setRoleId(adminRole.getId());
        userRole.setAssignedBy(admin.getId());
        userRoleRepository.save(userRole);

        // OD-04: bootstrap the first admin as Super Admin via permission group.
        permissionGroupService.ensureSuperAdminGroup();
        PermissionGroupService.PermissionGroupView superGroup = null;
        for (PermissionGroupService.PermissionGroupView g : permissionGroupService.listGroups()) {
            if ("SUPER_ADMIN".equals(g.code())) {
                superGroup = g;
                break;
            }
        }
        if (superGroup != null) {
            permissionGroupService.assignGroupToUser(admin.getId(), superGroup.id(), admin.getId());
        }

        IdentityAuditLog audit = new IdentityAuditLog();
        audit.setActorId(admin.getId());
        audit.setTargetUserId(admin.getId());
        audit.setAction("ADMIN_BOOTSTRAPPED");
        audit.setMetadata(Map.of("role", PublicRole.ADMIN.name(), "source", "bootstrap-command"));
        auditLogRepository.save(audit);

        log.info("Initial administrator created: userId={}", admin.getId());
        return admin.getId();
    }

    private String requireEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new BootstrapException(
                    "Administrator email is missing. Set REVOCART_BOOTSTRAP_ADMIN_EMAIL.");
        }
        String normalized = email.trim().toLowerCase();
        if (!EMAIL_PATTERN.matcher(normalized).matches()) {
            throw new BootstrapException(
                    "Administrator email is not valid. Check REVOCART_BOOTSTRAP_ADMIN_EMAIL.");
        }
        return normalized;
    }

    private String requirePassword(String password) {
        if (password == null || password.isBlank()) {
            throw new BootstrapException(
                    "Administrator password is missing. Set REVOCART_BOOTSTRAP_ADMIN_PASSWORD.");
        }
        if (password.length() < MIN_PASSWORD_LENGTH || password.length() > MAX_PASSWORD_LENGTH) {
            throw new BootstrapException(
                    "Administrator password must be between 8 and 128 characters.");
        }
        return password;
    }

    private String resolveFullName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return DEFAULT_FULL_NAME;
        }
        String trimmed = fullName.trim();
        if (trimmed.length() < 2 || trimmed.length() > 150) {
            throw new BootstrapException("Administrator full name must be between 2 and 150 characters.");
        }
        return trimmed;
    }
}
