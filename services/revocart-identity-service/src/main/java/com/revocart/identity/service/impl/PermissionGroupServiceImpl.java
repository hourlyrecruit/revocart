package com.revocart.identity.service.impl;

import com.revocart.identity.entity.GroupPermission;
import com.revocart.identity.entity.IdentityAuditLog;
import com.revocart.identity.entity.Permission;
import com.revocart.identity.entity.UserAccount;
import com.revocart.identity.entity.PermissionGroup;
import com.revocart.identity.entity.UserPermission;
import com.revocart.identity.entity.UserPermissionGroup;
import com.revocart.identity.entity.UserRole;
import com.revocart.identity.exception.IdentityException;
import com.revocart.identity.security.PublicRole;
import com.revocart.identity.repository.GroupPermissionRepository;
import com.revocart.identity.repository.IdentityAuditLogRepository;
import com.revocart.identity.repository.PermissionGroupRepository;
import com.revocart.identity.repository.PermissionRepository;
import com.revocart.identity.repository.RolePermissionRepository;
import com.revocart.identity.repository.UserAccountRepository;
import com.revocart.identity.repository.UserPermissionGroupRepository;
import com.revocart.identity.repository.UserPermissionRepository;
import com.revocart.identity.repository.UserRoleRepository;
import com.revocart.identity.dto.response.PermissionResponse;
import com.revocart.identity.service.PermissionGroupService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import com.revocart.identity.security.TokenRevocationService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
public class PermissionGroupServiceImpl implements PermissionGroupService {

    private static final Logger log = LoggerFactory.getLogger(PermissionGroupServiceImpl.class);
    private static final String CACHE_PREFIX = "perm:effective:";
    private static final long CACHE_TTL_SECONDS = 300;

    private final PermissionGroupRepository groupRepository;
    private final GroupPermissionRepository groupPermissionRepository;
    private final UserPermissionGroupRepository userGroupRepository;
    private final PermissionRepository permissionRepository;
    private final UserPermissionRepository userPermissionRepository;
    private final UserRoleRepository userRoleRepository;
    private final RolePermissionRepository rolePermissionRepository;
    private final StringRedisTemplate redis;
    private final UserAccountRepository userAccountRepository;
    private final IdentityAuditLogRepository auditLogRepository;

    @org.springframework.beans.factory.annotation.Autowired
    public PermissionGroupServiceImpl(PermissionGroupRepository groupRepository,
                                     GroupPermissionRepository groupPermissionRepository,
                                     UserPermissionGroupRepository userGroupRepository,
                                     PermissionRepository permissionRepository,
                                     UserPermissionRepository userPermissionRepository,
                                     UserRoleRepository userRoleRepository,
                                     RolePermissionRepository rolePermissionRepository,
                                     StringRedisTemplate redis,
                                     UserAccountRepository userAccountRepository,
                                     IdentityAuditLogRepository auditLogRepository) {
        this.groupRepository = groupRepository;
        this.groupPermissionRepository = groupPermissionRepository;
        this.userGroupRepository = userGroupRepository;
        this.permissionRepository = permissionRepository;
        this.userPermissionRepository = userPermissionRepository;
        this.userRoleRepository = userRoleRepository;
        this.rolePermissionRepository = rolePermissionRepository;
        this.redis = redis;
        this.userAccountRepository = userAccountRepository;
        this.auditLogRepository = auditLogRepository;
    }

    @Override
    @Transactional
    public PermissionGroupView createGroup(String code, String name, String description) {
        PermissionGroup group = new PermissionGroup();
        group.setCode(code);
        group.setName(name);
        group.setDescription(description);
        group = groupRepository.save(group);
        return new PermissionGroupView(group.getId(), group.getCode(), group.getName(), group.getDescription());
    }

    @Override
    @Transactional(readOnly = true)
    public PermissionGroupView getGroup(UUID id) {
        PermissionGroup group = groupRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Group not found: " + id));
        return new PermissionGroupView(group.getId(), group.getCode(), group.getName(), group.getDescription());
    }

    @Override
    @Transactional(readOnly = true)
    public List<PermissionGroupView> listGroups() {
        List<PermissionGroupView> result = new ArrayList<>();
        for (PermissionGroup g : groupRepository.findAll()) {
            result.add(new PermissionGroupView(g.getId(), g.getCode(), g.getName(), g.getDescription()));
        }
        return result;
    }

    @Override
    @Transactional
    public PermissionGroupView updateGroup(UUID id, String name, String description) {
        PermissionGroup group = groupRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Group not found: " + id));
        if (name != null) group.setName(name);
        if (description != null) group.setDescription(description);
        group = groupRepository.save(group);
        return new PermissionGroupView(group.getId(), group.getCode(), group.getName(), group.getDescription());
    }

    @Override
    @Transactional
    public void deleteGroup(UUID id) {
        for (UUID uid : userGroupRepository.findUserIdsByGroupId(id)) {
            invalidateCache(uid);
            bumpTokenVersion(uid);
        }
        groupRepository.deleteById(id);
    }

    @Override
    @Transactional
    public void assignPermissions(UUID groupId, java.util.Collection<String> permissionCodes) {
        groupPermissionRepository.deleteByGroupId(groupId);
        for (String code : permissionCodes) {
            Permission permission = permissionRepository.findByCode(code)
                    .orElseThrow(() -> new IllegalArgumentException("Unknown permission: " + code));
            GroupPermission gp = new GroupPermission();
            gp.setGroupId(groupId);
            gp.setPermissionId(permission.getId());
            gp.setPermission(permission);
            groupPermissionRepository.save(gp);
        }
        for (UUID uid : userGroupRepository.findUserIdsByGroupId(groupId)) {
            invalidateCache(uid);
            bumpTokenVersion(uid);
        }
    }

    @Override
    @Transactional
    public void assignGroupToUser(UUID userId, UUID groupId, UUID actorId) {
        if (isBuyerAccount(userId)) {
            throw new IdentityException(HttpStatus.BAD_REQUEST, "BUYER_PERMISSION_NOT_ALLOWED",
                    "Buyers cannot be granted permission groups.");
        }
        PermissionGroup group = groupRepository.findById(groupId).orElse(null);
        if (group != null && "SUPER_ADMIN".equals(group.getCode())) {
            List<UUID> existingMembers = userGroupRepository.findUserIdsByGroupId(groupId);
            if (!existingMembers.isEmpty() && !isSuperAdmin(actorId)) {
                throw new IllegalStateException("Only a SUPER_ADMIN may assign the SUPER_ADMIN group.");
            }
        }
        UserPermissionGroup upg = new UserPermissionGroup();
        upg.setUserId(userId);
        upg.setGroupId(groupId);
        upg.setAssignedBy(actorId);
        userGroupRepository.save(upg);
        invalidateCache(userId);
        bumpTokenVersion(userId);
    }

    @Override
    @Transactional
    public void removeGroupFromUser(UUID userId, UUID groupId) {
        PermissionGroup group = groupRepository.findById(groupId).orElse(null);
        if (group != null && "SUPER_ADMIN".equals(group.getCode())) {
            long members = userGroupRepository.countByGroupId(groupId);
            if (members <= 1) {
                throw new IllegalStateException("Cannot remove the last Super Admin.");
            }
        }
        userGroupRepository.deleteById(new UserPermissionGroup.UserPermissionGroupId(userId, groupId));
        invalidateCache(userId);
        bumpTokenVersion(userId);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isSuperAdmin(UUID userId) {
        List<UUID> groupIds = userGroupRepository.findGroupIdsByUserId(userId);
        for (UUID gid : groupIds) {
            PermissionGroup g = groupRepository.findById(gid).orElse(null);
            if (g != null && "SUPER_ADMIN".equals(g.getCode())) {
                return true;
            }
        }
        return false;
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

    @Override
    @Transactional(readOnly = true)
    public String getPermissionCatalogueVersion() {
        PermissionGroup group = groupRepository.findByCode("SUPER_ADMIN").orElse(null);
        return group == null ? null : group.getCatalogueVersion();
    }

    @Override
    @Transactional
    public boolean ensureSuperAdminGroup() {
        PermissionGroup group = groupRepository.findByCode("SUPER_ADMIN").orElse(null);
        if (group == null) {
            group = new PermissionGroup();
            group.setCode("SUPER_ADMIN");
            group.setName("Super Admin");
            group.setDescription("Full system access. Bootstrap-created.");
            group = groupRepository.save(group);
        }
        // Maintain the historical group_permissions rows for compatibility, but effective
        // access for SUPER_ADMIN is computed dynamically from the permission catalogue.
        groupPermissionRepository.deleteByGroupId(group.getId());
        List<Permission> permissions = permissionRepository.findAll();
        for (Permission p : permissions) {
            GroupPermission gp = new GroupPermission();
            gp.setGroupId(group.getId());
            gp.setPermissionId(p.getId());
            gp.setPermission(p);
            groupPermissionRepository.save(gp);
        }
        String previousVersion = group.getCatalogueVersion();
        String currentVersion = catalogueVersion(permissions);
        boolean changed = previousVersion != null && !currentVersion.equals(previousVersion);

        for (UUID uid : userGroupRepository.findUserIdsByGroupId(group.getId())) {
            invalidateCache(uid);
        }

        if (changed && auditLogRepository != null) {
            IdentityAuditLog audit = new IdentityAuditLog();
            audit.setAction("PERMISSION_CATALOGUE_VERSION_CHANGED");
            audit.setMetadata(java.util.Map.of(
                    "previousVersion", previousVersion,
                    "currentVersion", currentVersion,
                    "cause", "permission catalogue synchronization"
            ));
            auditLogRepository.save(audit);
        }

        group.setCatalogueVersion(currentVersion);
        groupRepository.save(group);
        return changed;
    }

    private String catalogueVersion(List<Permission> permissions) {
        List<String> codes = permissions.stream()
                .map(Permission::getCode)
                .sorted()
                .toList();
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String code : codes) {
                digest.update(code.getBytes(StandardCharsets.UTF_8));
                digest.update((byte) '\n');
            }
            byte[] hash = digest.digest();
            StringBuilder builder = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                builder.append(String.format("%02x", b));
            }
            return builder.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<UUID> findSuperAdminUserIds() {
        PermissionGroup group = groupRepository.findByCode("SUPER_ADMIN").orElse(null);
        if (group == null) {
            return List.of();
        }
        return userGroupRepository.findUserIdsByGroupId(group.getId());
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> effectivePermissions(UUID userId) {
        String cacheKey = CACHE_PREFIX + userId;
        try {
            String cached = redis.opsForValue().get(cacheKey);
            if (cached != null && !cached.isBlank()) {
                return List.of(cached.split(","));
            }
        } catch (RuntimeException ex) {
            log.warn("Failed to read effective-permission cache for user {}", userId, ex);
        }

        // Dynamic SUPER_ADMIN access: every permission in the catalogue, regardless of
        // manually maintained group_permissions rows.
        if (isSuperAdmin(userId)) {
            List<String> all = permissionRepository.findAll().stream()
                    .map(Permission::getCode)
                    .distinct()
                    .sorted()
                    .toList();
            return all;
        }

        Set<String> codes = new LinkedHashSet<>();
        // Role-based permissions
        for (com.revocart.identity.entity.UserRole ur : userRoleRepository.findByUserIdWithRole(userId)) {
            if (ur.getRoleId() != null) {
                codes.addAll(rolePermissionRepository.findPermissionCodesByRoleIds(List.of(ur.getRoleId())));
            }
        }
        // Group-based permissions
        List<UUID> groupIds = userGroupRepository.findGroupIdsByUserId(userId);
        if (!groupIds.isEmpty()) {
            codes.addAll(groupPermissionRepository.findPermissionCodesByGroupIds(groupIds));
        }
        // Direct user overrides (allow)
        for (UserPermission up : userPermissionRepository.findByUserIdWithPermission(userId)) {
            if (up.getPermission() != null) {
                codes.add(up.getPermission().getCode());
            }
        }
        List<String> result = new ArrayList<>(codes);
        try {
            redis.opsForValue().set(cacheKey, String.join(",", result), CACHE_TTL_SECONDS, TimeUnit.SECONDS);
        } catch (RuntimeException ex) {
            log.warn("Failed to write effective-permission cache for user {}", userId, ex);
        }
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public void invalidateEffectivePermissions(UUID userId) {
        if (userId == null) {
            return;
        }
        invalidateCache(userId);
    }

    private void invalidateCache(UUID userId) {
        if (redis == null) {
            return;
        }
        try {
            redis.delete(CACHE_PREFIX + userId);
        } catch (RuntimeException ex) {
            log.warn("Failed to invalidate effective-permission cache for user {}", userId, ex);
        }
    }

    private boolean isBuyerAccount(UUID userId) {
        List<UserRole> roles = userRoleRepository.findByUserIdWithRole(userId);
        boolean hasBuyer = roles.stream()
                .anyMatch(ur -> ur.getRole() != null && ur.getRole().getCode() == PublicRole.BUYER);
        boolean hasAdmin = roles.stream()
                .anyMatch(ur -> ur.getRole() != null && ur.getRole().getCode() == PublicRole.ADMIN);
        return hasBuyer && !hasAdmin;
    }

    private void bumpTokenVersion(UUID userId) {
        userAccountRepository.findById(userId).ifPresent(u -> {
            u.setTokenVersion(u.getTokenVersion() + 1);
            userAccountRepository.save(u);
            if (redis != null) {
                try {
                    redis.opsForValue().set(TokenRevocationService.USER_TOKEN_VERSION_PREFIX + userId,
                            String.valueOf(u.getTokenVersion()), java.time.Duration.ofHours(24));
                } catch (RuntimeException ignored) {
                }
            }
        });
    }
}
