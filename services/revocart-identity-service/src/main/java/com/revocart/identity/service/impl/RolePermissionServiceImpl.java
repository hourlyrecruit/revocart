package com.revocart.identity.service.impl;

import com.revocart.identity.config.CorrelationIdFilter;
import com.revocart.identity.dto.response.PermissionResponse;
import com.revocart.identity.dto.response.RolePermissionsResponse;
import com.revocart.identity.entity.IdentityAuditLog;
import com.revocart.identity.entity.Permission;
import com.revocart.identity.entity.Role;
import com.revocart.identity.entity.RolePermission;
import com.revocart.identity.exception.IdentityException;
import com.revocart.identity.security.TokenRevocationService;
import com.revocart.identity.repository.IdentityAuditLogRepository;
import com.revocart.identity.repository.PermissionRepository;
import com.revocart.identity.repository.RefreshSessionRepository;
import com.revocart.identity.repository.RolePermissionRepository;
import com.revocart.identity.repository.RoleRepository;
import com.revocart.identity.repository.UserAccountRepository;
import com.revocart.identity.security.PublicRole;
import com.revocart.identity.service.AdminLockoutGuard;
import com.revocart.identity.service.IdentityAuditRecorder;
import com.revocart.identity.service.PermissionGroupService;
import com.revocart.identity.service.RolePermissionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class RolePermissionServiceImpl implements RolePermissionService {

    private static final Logger log = LoggerFactory.getLogger(RolePermissionServiceImpl.class);

    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final RolePermissionRepository rolePermissionRepository;
    private final UserAccountRepository userAccountRepository;
    private final RefreshSessionRepository refreshSessionRepository;
    private final IdentityAuditLogRepository auditLogRepository;
    private final AdminLockoutGuard adminLockoutGuard;
    private final IdentityAuditRecorder identityAuditRecorder;
    private final TokenRevocationService tokenRevocationService;
    private final PermissionGroupService permissionGroupService;

    public RolePermissionServiceImpl(RoleRepository roleRepository,
                                     PermissionRepository permissionRepository,
                                     RolePermissionRepository rolePermissionRepository,
                                     UserAccountRepository userAccountRepository,
                                     RefreshSessionRepository refreshSessionRepository,
                                     IdentityAuditLogRepository auditLogRepository,
                                     AdminLockoutGuard adminLockoutGuard,
                                     IdentityAuditRecorder identityAuditRecorder,
                                     TokenRevocationService tokenRevocationService,
                                     PermissionGroupService permissionGroupService) {
        this.roleRepository = roleRepository;
        this.permissionRepository = permissionRepository;
        this.rolePermissionRepository = rolePermissionRepository;
        this.userAccountRepository = userAccountRepository;
        this.refreshSessionRepository = refreshSessionRepository;
        this.auditLogRepository = auditLogRepository;
        this.adminLockoutGuard = adminLockoutGuard;
        this.identityAuditRecorder = identityAuditRecorder;
        this.tokenRevocationService = tokenRevocationService;
        this.permissionGroupService = permissionGroupService;
    }

    @Override
    @Transactional(readOnly = true)
    public RolePermissionsResponse getPermissions(PublicRole roleCode) {
        Role role = requireRole(roleCode);
        List<String> permissions = rolePermissionRepository.findByRoleIdWithPermission(role.getId()).stream()
                .map(mapping -> mapping.getPermission().getCode())
                .distinct()
                .sorted()
                .toList();
        return new RolePermissionsResponse(role.getCode(), permissions);
    }

    @Override
    @Transactional
    public RolePermissionsResponse replacePermissions(UUID actorId, PublicRole roleCode, List<String> permissionCodes) {
        if (!permissionGroupService.isSuperAdmin(actorId)) {
            throw new IdentityException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "Only a SUPER_ADMIN may modify role permission mappings.");
        }
        adminLockoutGuard.lockPermissionManagement();

        Role role = requireRole(roleCode);
        List<String> uniqueCodes = new LinkedHashSet<>(permissionCodes).stream().toList();
        if (roleCode == PublicRole.BUYER && !uniqueCodes.isEmpty()) {
            throw new IdentityException(HttpStatus.BAD_REQUEST, "BUYER_PERMISSION_NOT_ALLOWED",
                    "Buyers cannot be granted admin or staff permissions.");
        }

        Map<String, Permission> permissionByCode = permissionRepository.findByCodeIn(uniqueCodes).stream()
                .collect(Collectors.toMap(Permission::getCode, Function.identity()));

        List<String> unknownCodes = uniqueCodes.stream()
                .filter(code -> !permissionByCode.containsKey(code))
                .toList();
        if (!unknownCodes.isEmpty()) {
            throw new IdentityException(HttpStatus.BAD_REQUEST, "PERMISSION_NOT_FOUND",
                    "Unknown permission code(s): " + String.join(", ", unknownCodes));
        }

        rolePermissionRepository.deleteByRoleId(role.getId());
        for (String code : uniqueCodes) {
            RolePermission mapping = new RolePermission();
            mapping.setRoleId(role.getId());
            mapping.setPermissionId(permissionByCode.get(code).getId());
            rolePermissionRepository.save(mapping);
        }

        rolePermissionRepository.flush();
        if (!adminLockoutGuard.activeAdministratorCanManagePermissions()) {
            identityAuditRecorder.recordRejected(actorId, null, "ROLE_PERMISSIONS_UPDATE_REJECTED",
                    Map.of("reason", "ADMIN_LOCKOUT_PREVENTED", "role", role.getCode().name()));
            throw new IdentityException(HttpStatus.CONFLICT, "IDENTITY_ADMIN_LOCKOUT_PREVENTED",
                    "This change would leave no active administrator able to manage role permissions.");
        }

        Instant now = Instant.now();
        List<UUID> affectedUserIds = userAccountRepository.findUserIdsByRoleId(role.getId());
        int affectedUsers = userAccountRepository.incrementTokenVersionForRole(role.getId());
        refreshSessionRepository.revokeAllForRole(role.getId(), now);
        for (UUID affectedUserId : affectedUserIds) {
            permissionGroupService.invalidateEffectivePermissions(affectedUserId);
            if (tokenRevocationService != null) {
                userAccountRepository.findById(affectedUserId).ifPresent(u ->
                        tokenRevocationService.publishTokenVersion(affectedUserId, u.getTokenVersion()));
            }
        }

        recordAudit(actorId, "ROLE_PERMISSIONS_UPDATED", Map.of(
                "role", role.getCode().name(),
                "permissions", uniqueCodes,
                "affectedUsers", affectedUsers
        ));
        log.info("Role permissions updated: role={} permissionCount={} affectedUsers={}",
                role.getCode(), uniqueCodes.size(), affectedUsers);

        return new RolePermissionsResponse(role.getCode(), uniqueCodes.stream().sorted().toList());
    }

    private List<PermissionResponse> buildPermissionResponses() {
        List<Permission> permissions = permissionRepository.findAll();
        List<PermissionResponse> result = new ArrayList<>();
        java.util.Set<String> seen = new java.util.LinkedHashSet<>();
        for (Permission p : permissions) {
            if (p.getCode() == null || !seen.add(p.getCode())) {
                continue;
            }
            result.add(new PermissionResponse(p.getCode(), p.getDescription(), p.getModuleScope(), p.getDescription()));
        }
        result.sort(java.util.Comparator.comparing(PermissionResponse::code,
                java.util.Comparator.nullsLast(String::compareTo)));
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public List<PermissionResponse> listPermissions() {
        return buildPermissionResponses();
    }

    private Role requireRole(PublicRole roleCode) {
        return roleRepository.findByCode(roleCode)
                .orElseThrow(() -> new IdentityException(HttpStatus.NOT_FOUND, "IDENTITY_ROLE_NOT_FOUND",
                        "Public role is not configured: " + roleCode));
    }

    private void recordAudit(UUID actorId, String action, Map<String, Object> metadata) {
        IdentityAuditLog audit = new IdentityAuditLog();
        audit.setActorId(actorId);
        audit.setAction(action);
        audit.setMetadata(metadata);
        audit.setCorrelationId(MDC.get(CorrelationIdFilter.CORRELATION_ID_MDC_KEY));
        auditLogRepository.save(audit);
    }
}
