package com.revocart.identity.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.identity.dto.request.CreateStaffUserRequest;
import com.revocart.identity.dto.request.UpdateRolePermissionsRequest;
import com.revocart.identity.dto.request.UpdateUserPermissionsRequest;
import com.revocart.identity.dto.request.UpdateUserStatusRequest;
import com.revocart.identity.dto.response.PermissionResponse;
import com.revocart.identity.dto.response.RolePermissionsResponse;
import com.revocart.identity.dto.response.UserProfileResponse;
import com.revocart.identity.exception.ErrorResponse;
import com.revocart.identity.security.PublicRole;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import com.revocart.identity.service.AdminIdentityService;
import com.revocart.identity.service.PermissionGroupService;
import com.revocart.identity.service.RolePermissionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Administrative identity endpoints.
 *
 * <p>Access needs the {@code ADMIN} public role (URL rule in
 * {@link com.revocart.identity.security.SecurityConfig}) and the permission code stated on each
 * method. Permission codes are the ones seeded in the Flyway migrations, e.g.
 * {@code IDENTITY_STAFF_CREATE}.</p>
 */
@Tag(name = "02 - Admin", description = "Manages Admin operations for this service.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    private final AdminIdentityService adminIdentityService;
    private final RolePermissionService rolePermissionService;
    private final PermissionGroupService permissionGroupService;

    public AdminController(AdminIdentityService adminIdentityService,
                           RolePermissionService rolePermissionService,
                           PermissionGroupService permissionGroupService) {
        this.adminIdentityService = adminIdentityService;
        this.rolePermissionService = rolePermissionService;
        this.permissionGroupService = permissionGroupService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Staff user created.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = UserProfileResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED or PERMISSION_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ROLE_ADMIN and IDENTITY_STAFF_CREATE, or delegation rules reject the request.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "IDENTITY_DUPLICATE_EMAIL_OR_PHONE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAuthority('IDENTITY_STAFF_CREATE')")
    @Operation(summary = "Create an internal staff account",
            description = """
                    PURPOSE:
                    Creates an internal staff account for RevoCart administration and operational management.

                    WHAT THIS API DOES:
                    Validates staff information, checks for duplicate email or phone, and creates the account with an initial status.

                    WHEN TO USE:
                    Use when an authorized administrator needs to register a new internal team member.

                    IMPORTANT BUSINESS RULES:
                    - Creates an internal staff account.
                    - Does not automatically assign a public BUYER role.
                    - Permission assignment follows the Identity Service RBAC model.

                    AUTHORIZATION:
                    Requires ROLE_ADMIN at the gateway and IDENTITY_STAFF_CREATE in the identity service.
                    """)
    @PostMapping("/staff-users")
    public ResponseEntity<UserProfileResponse> createStaffUser(@AuthenticationPrincipal Jwt jwt,
                                                               @Valid @RequestBody CreateStaffUserRequest request) {
        UserProfileResponse response = adminIdentityService.createStaffUser(UUID.fromString(jwt.getSubject()), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Roles and direct grants replaced.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = UserProfileResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED, ROLE_NOT_FOUND or PERMISSION_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ROLE_ADMIN and IDENTITY_PERM_MANAGE, or the caller cannot modify this account.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "IDENTITY_USER_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "IDENTITY_ADMIN_LOCKOUT_PREVENTED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAuthority('IDENTITY_PERM_MANAGE')")
    @Operation(summary = "Replace a user's roles and direct permissions",
            description = """
                    PURPOSE:
                    Replaces the roles and direct permission grants for a user.

                    WHAT THIS API DOES:
                    Validates the supplied role and permission codes, replaces the user's role and direct permission assignments, and updates session state.

                    WHEN TO USE:
                    Use when an authorized administrator needs to change a user's access.

                    IMPORTANT BUSINESS RULES:
                    - Only SUPER_ADMIN callers may modify role permission mappings at the role level; user-level changes require IDENTITY_PERM_MANAGE.
                    - Admin lockout is prevented.

                    AUTHORIZATION:
                    Requires ROLE_ADMIN at the gateway and IDENTITY_PERM_MANAGE in the identity service.
                    """)
    @PutMapping("/users/{userId}/permissions")
    public ResponseEntity<UserProfileResponse> updateUserPermissions(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID userId,
            @Valid @RequestBody UpdateUserPermissionsRequest request) {
        return ResponseEntity.ok(
                adminIdentityService.updateUserPermissions(UUID.fromString(jwt.getSubject()), userId, request));
    }

    @PreAuthorize("hasAuthority('IDENTITY_PERM_MANAGE')")
    @Operation(summary = "Assign a permission group to a user",
            description = "Assigns a permission group to a staff user. Buyers cannot receive permission groups.")
    @PostMapping("/users/{userId}/permission-groups/{groupId}")
    public ResponseEntity<Void> assignPermissionGroup(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID userId,
            @PathVariable UUID groupId) {
        permissionGroupService.assignGroupToUser(userId, groupId, UUID.fromString(jwt.getSubject()));
        return ResponseEntity.noContent().build();
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Account status changed.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = UserProfileResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED or IDENTITY_INVALID_STATE_TRANSITION.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ROLE_ADMIN and IDENTITY_USER_STATUS, or the caller cannot change this account status.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "IDENTITY_USER_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "IDENTITY_INVALID_STATE_TRANSITION, IDENTITY_LAST_SUPER_ADMIN_PROTECTED or IDENTITY_ADMIN_LOCKOUT_PREVENTED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAuthority('IDENTITY_USER_STATUS')")
    @Operation(summary = "Change a user's account status",
            description = """
                    PURPOSE:
                    Activates, suspends, or deactivates a user account.

                    WHAT THIS API DOES:
                    Validates the requested status transition and updates the account status.

                    WHEN TO USE:
                    Use when an authorized administrator needs to change account access.

                    IMPORTANT BUSINESS RULES:
                    - State transitions follow the Identity Service rules.
                    - Admin lockout is prevented.

                    AUTHORIZATION:
                    Requires ROLE_ADMIN at the gateway and IDENTITY_USER_STATUS in the identity service.
                    """)
    @PostMapping("/users/{userId}/status")
    public ResponseEntity<UserProfileResponse> updateUserStatus(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID userId,
            @Valid @RequestBody UpdateUserStatusRequest request) {
        return ResponseEntity.ok(
                adminIdentityService.updateUserStatus(UUID.fromString(jwt.getSubject()), userId, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Current permission codes for the role.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = RolePermissionsResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED; unknown role code.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ROLE_ADMIN and IDENTITY_ROLE_PERM_READ.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "IDENTITY_ROLE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAuthority('IDENTITY_ROLE_PERM_READ')")
    @Operation(summary = "Get the direct permissions assigned to a role",
            description = """
                    PURPOSE:
                    Returns the permission codes directly mapped to a public role.

                    WHAT THIS API DOES:
                    Looks up the role and returns its directly assigned permission codes. It does not include group or user-level grants.

                    WHEN TO USE:
                    Use to inspect or compare direct role-permission mappings.

                    IMPORTANT BUSINESS RULES:
                    - Returns only direct role-permission mappings.
                    - Does not include permission-group or user-level grants.

                    AUTHORIZATION:
                    Requires ROLE_ADMIN at the gateway and IDENTITY_ROLE_PERM_READ in the identity service.
                    """)
    @GetMapping("/roles/{roleCode}/permissions")
    public ResponseEntity<RolePermissionsResponse> getRolePermissions(@PathVariable PublicRole roleCode) {
        return ResponseEntity.ok(rolePermissionService.getPermissions(roleCode));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Role permissions replaced.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = RolePermissionsResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED or PERMISSION_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ROLE_ADMIN and IDENTITY_ROLE_PERM_MANAGE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "IDENTITY_ROLE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "IDENTITY_ADMIN_LOCKOUT_PREVENTED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAuthority('IDENTITY_ROLE_PERM_MANAGE')")
    @Operation(summary = "Replace the direct permissions assigned to a role",
            description = """
                    PURPOSE:
                    Replaces the direct permission codes mapped to a public role.

                    WHAT THIS API DOES:
                    Validates the supplied permission codes, replaces the role's direct mappings, and updates affected users.

                    WHEN TO USE:
                    Use when an authorized SUPER_ADMIN needs to change role permissions.

                    IMPORTANT BUSINESS RULES:
                    - Only SUPER_ADMIN callers may modify role permission mappings.
                    - Admin lockout is prevented.

                    AUTHORIZATION:
                    Requires ROLE_ADMIN at the gateway and IDENTITY_ROLE_PERM_MANAGE in the identity service.
                    """)
    @PutMapping("/roles/{roleCode}/permissions")
    public ResponseEntity<RolePermissionsResponse> replaceRolePermissions(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable PublicRole roleCode,
            @Valid @RequestBody UpdateRolePermissionsRequest request) {
        return ResponseEntity.ok(rolePermissionService.replacePermissions(
                UUID.fromString(jwt.getSubject()), roleCode, request.permissions()));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "All permission codes in the catalogue.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = PermissionResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ROLE_ADMIN and IDENTITY_ROLE_PERM_READ.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAuthority('IDENTITY_ROLE_PERM_READ')")
    @Operation(summary = "Get all permission codes in the catalogue",
            description = """
                    PURPOSE:
                    Returns every permission code in the permission catalogue, regardless of role, group, or user assignment.

                    WHAT THIS API DOES:
                    Reads the permission catalogue and returns all entries sorted by code.

                    WHEN TO USE:
                    Use to render the complete permission list for administration.

                    IMPORTANT BUSINESS RULES:
                    - Does not filter by role, group, or user.
                    - Distinct and sorted by code.

                    AUTHORIZATION:
                    Requires ROLE_ADMIN at the gateway and IDENTITY_ROLE_PERM_READ in the identity service.
                    """)
    @GetMapping("/permissions")
    public ResponseEntity<List<PermissionResponse>> getPermissionCatalogue() {
        return ResponseEntity.ok(permissionGroupService.listPermissions());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Current permission catalogue version.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = Map.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ROLE_ADMIN and IDENTITY_ROLE_PERM_READ.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAuthority('IDENTITY_ROLE_PERM_READ')")
    @Operation(summary = "Get the permission catalogue version",
            description = """
                    PURPOSE:
                    Returns the current SHA-256 version of the permission catalogue.

                    WHAT THIS API DOES:
                    Reads the catalogue version stored on the SUPER_ADMIN permission group.

                    WHEN TO USE:
                    Use to detect changes in the permission catalogue.

                    AUTHORIZATION:
                    Requires ROLE_ADMIN at the gateway and IDENTITY_ROLE_PERM_READ in the identity service.
                    """)
    @GetMapping("/permission-catalogue/version")
    public ResponseEntity<Map<String, Object>> getPermissionCatalogueVersion() {
        return ResponseEntity.ok(Map.of("version", permissionGroupService.getPermissionCatalogueVersion()));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "SUPER_ADMIN sessions invalidated."),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ROLE_ADMIN, IDENTITY_PERM_MANAGE and a SUPER_ADMIN caller.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAuthority('IDENTITY_PERM_MANAGE')")
    @Operation(summary = "Invalidate all SUPER_ADMIN sessions",
            description = """
                    PURPOSE:
                    Invalidates all active sessions for SUPER_ADMIN users.

                    WHAT THIS API DOES:
                    Revokes refresh sessions and bumps token versions for all SUPER_ADMIN users.

                    WHEN TO USE:
                    Use after a permission catalogue change that requires re-authentication.

                    IMPORTANT BUSINESS RULES:
                    - Only a SUPER_ADMIN caller may invalidate SUPER_ADMIN sessions.

                    AUTHORIZATION:
                    Requires ROLE_ADMIN at the gateway, IDENTITY_PERM_MANAGE in the identity service, and a SUPER_ADMIN caller.
                    """)
    @PostMapping("/super-admin/sessions/invalidate")
    public ResponseEntity<Void> invalidateSuperAdminSessions(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody(required = false) Map<String, String> request) {
        String reason = request == null ? null : request.get("reason");
        adminIdentityService.invalidateSuperAdminSessions(UUID.fromString(jwt.getSubject()), reason);
        return ResponseEntity.noContent().build();
    }
}