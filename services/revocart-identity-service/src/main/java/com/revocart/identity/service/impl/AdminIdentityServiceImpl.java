package com.revocart.identity.service.impl;

import com.revocart.identity.config.CorrelationIdFilter;
import com.revocart.identity.dto.request.CreateStaffUserRequest;
import com.revocart.identity.dto.request.UpdateUserPermissionsRequest;
import com.revocart.identity.dto.request.UpdateUserStatusRequest;
import com.revocart.identity.dto.response.UserProfileResponse;
import com.revocart.identity.entity.AccountStatus;
import com.revocart.identity.entity.IdentityAuditLog;
import com.revocart.identity.entity.Permission;
import com.revocart.identity.entity.Role;
import com.revocart.identity.entity.UserAccount;
import com.revocart.identity.security.TokenRevocationService;
import com.revocart.identity.entity.UserPermission;
import com.revocart.identity.entity.UserRole;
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
import com.revocart.identity.service.AdminIdentityService;
import com.revocart.identity.service.AdminLockoutGuard;
import com.revocart.identity.service.IdentityAuditRecorder;
import com.revocart.identity.service.PermissionGroupService;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class AdminIdentityServiceImpl implements AdminIdentityService {

    private static final String ADMIN_LOCKOUT_REASON = "ADMIN_LOCKOUT_PREVENTED";

    private final UserAccountRepository userAccountRepository;
    private final RoleRepository roleRepository;
    private final UserRoleRepository userRoleRepository;
    private final PermissionRepository permissionRepository;
    private final UserPermissionRepository userPermissionRepository;
    private final RefreshSessionRepository refreshSessionRepository;
    private final IdentityAuditLogRepository auditLogRepository;
    private final OutboxService outboxService;
    private final PasswordEncoder passwordEncoder;
    private final IdentityMapper identityMapper;
    private final AdminLockoutGuard adminLockoutGuard;
    private final IdentityAuditRecorder identityAuditRecorder;
    private final TokenRevocationService tokenRevocationService;
    private final PermissionGroupService permissionGroupService;

    public AdminIdentityServiceImpl(UserAccountRepository userAccountRepository,
                                    RoleRepository roleRepository,
                                    UserRoleRepository userRoleRepository,
                                    PermissionRepository permissionRepository,
                                    UserPermissionRepository userPermissionRepository,
                                    RefreshSessionRepository refreshSessionRepository,
                                    IdentityAuditLogRepository auditLogRepository,
                                    OutboxService outboxService,
                                    PasswordEncoder passwordEncoder,
                                    IdentityMapper identityMapper,
                                    AdminLockoutGuard adminLockoutGuard,
                                    IdentityAuditRecorder identityAuditRecorder,
                                    TokenRevocationService tokenRevocationService,
                                    PermissionGroupService permissionGroupService) {
        this.userAccountRepository = userAccountRepository;
        this.roleRepository = roleRepository;
        this.userRoleRepository = userRoleRepository;
        this.permissionRepository = permissionRepository;
        this.userPermissionRepository = userPermissionRepository;
        this.refreshSessionRepository = refreshSessionRepository;
        this.auditLogRepository = auditLogRepository;
        this.outboxService = outboxService;
        this.passwordEncoder = passwordEncoder;
        this.identityMapper = identityMapper;
        this.adminLockoutGuard = adminLockoutGuard;
        this.identityAuditRecorder = identityAuditRecorder;
        this.tokenRevocationService = tokenRevocationService;
        this.permissionGroupService = permissionGroupService;
    }

    @Override
    @Transactional
    public UserProfileResponse createStaffUser(UUID adminId, CreateStaffUserRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        String normalizedPhone = request.phone() != null && !request.phone().isBlank() ? request.phone().trim() : null;

        if (userAccountRepository.existsByEmailIgnoreCase(normalizedEmail)
                || (normalizedPhone != null && userAccountRepository.existsByPhone(normalizedPhone))) {
            throw new IdentityException(HttpStatus.CONFLICT, "IDENTITY_DUPLICATE_EMAIL_OR_PHONE",
                    "A user with this email or phone already exists.");
        }

        UserAccount staff = new UserAccount();
        staff.setFullName(request.fullName().trim());
        staff.setEmail(normalizedEmail);
        staff.setPhone(normalizedPhone);
        staff.setPasswordHash(passwordEncoder.encode(request.temporaryPassword()));
        staff.setAccountStatus(AccountStatus.ACTIVE);
        staff.setInternalStaff(true);
        staff = userAccountRepository.save(staff);

        if (request.permissions() != null && !request.permissions().isEmpty()) {
            grantPermissions(staff.getId(), adminId, request.permissions());
        }

        recordAudit(adminId, staff.getId(), "STAFF_USER_CREATED", Map.of("internalStaff", true));
        outboxService.enqueue(
                OutboxService.TOPIC_ACCOUNT_STATUS,
                "UserAccountRegistered",
                staff.getId().toString(),
                Map.of(
                        "userId", staff.getId().toString(),
                        "isInternalStaff", true,
                        "accountStatus", staff.getAccountStatus().name()
                )
        );

        return identityMapper.toUserProfileResponse(
                staff,
                userRoleRepository.findByUserIdWithRole(staff.getId()),
                userPermissionRepository.findByUserIdWithPermission(staff.getId())
        );
    }

    @Override
    @Transactional
    public UserProfileResponse updateUserPermissions(UUID adminId, UUID targetUserId, UpdateUserPermissionsRequest request) {
        adminLockoutGuard.lockPermissionManagement();

        UserAccount user = userAccountRepository.findById(targetUserId)
                .orElseThrow(() -> new IdentityException(HttpStatus.NOT_FOUND, "IDENTITY_USER_NOT_FOUND",
                        "User account not found."));

        userRoleRepository.deleteByUserId(targetUserId);
        for (PublicRole roleCode : request.roles().stream().distinct().toList()) {
            Role role = roleRepository.findByCode(roleCode)
                    .orElseThrow(() -> new IdentityException(HttpStatus.BAD_REQUEST, "ROLE_NOT_FOUND",
                            "Role not found: " + roleCode));
            UserRole userRole = new UserRole();
            userRole.setUserId(targetUserId);
            userRole.setRoleId(role.getId());
            userRole.setRole(role);
            userRole.setAssignedBy(adminId);
            userRoleRepository.save(userRole);
        }

        userPermissionRepository.deleteByUserId(targetUserId);
        if (request.permissions() != null && !request.permissions().isEmpty()) {
            grantPermissions(targetUserId, adminId, request.permissions());
        }

        userPermissionRepository.flush();
        if (!adminLockoutGuard.activeAdministratorCanManagePermissions()) {
            identityAuditRecorder.recordRejected(adminId, targetUserId, "USER_PERMISSIONS_UPDATE_REJECTED",
                    Map.of("reason", ADMIN_LOCKOUT_REASON));
            throw lockoutException();
        }

        user.setTokenVersion(user.getTokenVersion() + 1);
        userAccountRepository.save(user);
        refreshSessionRepository.revokeAllForUser(targetUserId, Instant.now());
        permissionGroupService.invalidateEffectivePermissions(targetUserId);
        if (tokenRevocationService != null) {
            tokenRevocationService.publishTokenVersion(targetUserId, user.getTokenVersion());
        }

        recordAudit(adminId, targetUserId, "USER_PERMISSIONS_UPDATED",
                Map.of("tokenVersion", user.getTokenVersion()));
        outboxService.enqueue(
                OutboxService.TOPIC_ACCOUNT_STATUS,
                "UserPermissionsChanged",
                targetUserId.toString(),
                Map.of(
                        "userId", targetUserId.toString(),
                        "tokenVersion", user.getTokenVersion()
                )
        );

        return identityMapper.toUserProfileResponse(
                user,
                userRoleRepository.findByUserIdWithRole(targetUserId),
                userPermissionRepository.findByUserIdWithPermission(targetUserId)
        );
    }

    @Override
    @Transactional
    public UserProfileResponse updateUserStatus(UUID adminId, UUID targetUserId, UpdateUserStatusRequest request) {
        adminLockoutGuard.lockPermissionManagement();

        UserAccount user = userAccountRepository.findById(targetUserId)
                .orElseThrow(() -> new IdentityException(HttpStatus.NOT_FOUND, "IDENTITY_USER_NOT_FOUND",
                        "User account not found."));

        AccountStatus current = user.getAccountStatus();
        AccountStatus target = request.targetStatus();

        if (current == AccountStatus.DEACTIVATED && target != AccountStatus.DEACTIVATED) {
            throw new IdentityException(HttpStatus.CONFLICT, "IDENTITY_INVALID_STATE_TRANSITION",
                    "Deactivated accounts cannot be reactivated.");
        }
        if (target == AccountStatus.PENDING_VERIFICATION) {
            throw new IdentityException(HttpStatus.BAD_REQUEST, "IDENTITY_INVALID_STATE_TRANSITION",
                    "Cannot transition user back to PENDING_VERIFICATION.");
        }

        user.setAccountStatus(target);
        boolean removesAdministratorAccess = target == AccountStatus.SUSPENDED
                || target == AccountStatus.DEACTIVATED;
        if (removesAdministratorAccess) {
            user.setTokenVersion(user.getTokenVersion() + 1);
            refreshSessionRepository.revokeAllForUser(targetUserId, Instant.now());
            if (tokenRevocationService != null) {
                tokenRevocationService.publishTokenVersion(targetUserId, user.getTokenVersion());
            }
        }
        userAccountRepository.saveAndFlush(user);

        if (removesAdministratorAccess && !adminLockoutGuard.activeAdministratorCanManagePermissions()) {
            identityAuditRecorder.recordRejected(adminId, targetUserId, "USER_STATUS_UPDATE_REJECTED",
                    Map.of("reason", ADMIN_LOCKOUT_REASON, "requestedStatus", target.name()));
            throw lockoutException();
        }

        recordAudit(adminId, targetUserId, "USER_STATUS_CHANGED",
                Map.of("from", current.name(), "to", target.name(), "reason", request.reason()));
        outboxService.enqueue(
                OutboxService.TOPIC_ACCOUNT_STATUS,
                "UserAccountStatusChanged",
                targetUserId.toString(),
                Map.of(
                        "userId", targetUserId.toString(),
                        "previousStatus", current.name(),
                        "newStatus", target.name(),
                        "tokenVersion", user.getTokenVersion()
                )
        );

        return identityMapper.toUserProfileResponse(
                user,
                userRoleRepository.findByUserIdWithRole(targetUserId),
                userPermissionRepository.findByUserIdWithPermission(targetUserId)
        );
    }

    private void grantPermissions(UUID userId,
                                  UUID adminId,
                                  List<CreateStaffUserRequest.PermissionGrantItem> grants) {
        List<String> codes = grants.stream()
                .map(CreateStaffUserRequest.PermissionGrantItem::permissionCode)
                .distinct()
                .toList();

        Map<String, Permission> permissionByCode = permissionRepository.findByCodeIn(codes).stream()
                .collect(Collectors.toMap(Permission::getCode, Function.identity()));

        for (CreateStaffUserRequest.PermissionGrantItem grant : grants) {
            Permission permission = permissionByCode.get(grant.permissionCode());
            if (permission == null) {
                throw new IdentityException(HttpStatus.BAD_REQUEST, "PERMISSION_NOT_FOUND",
                        "Unknown permission code: " + grant.permissionCode());
            }
            UserPermission up = new UserPermission();
            up.setUserId(userId);
            up.setPermissionId(permission.getId());
            up.setPermission(permission);
            up.setLocationScope(grant.locationScope());
            up.setAssignedBy(adminId);
            userPermissionRepository.save(up);
        }
    }

    private IdentityException lockoutException() {
        return new IdentityException(HttpStatus.CONFLICT, "IDENTITY_ADMIN_LOCKOUT_PREVENTED",
                "This change would leave no active administrator able to manage role permissions.");
    }

    private void recordAudit(UUID actorId, UUID targetUserId, String action, Map<String, Object> metadata) {
        IdentityAuditLog audit = new IdentityAuditLog();
        audit.setActorId(actorId);
        audit.setTargetUserId(targetUserId);
        audit.setAction(action);
        audit.setMetadata(metadata);
        audit.setCorrelationId(MDC.get(CorrelationIdFilter.CORRELATION_ID_MDC_KEY));
        auditLogRepository.save(audit);
    }
}
