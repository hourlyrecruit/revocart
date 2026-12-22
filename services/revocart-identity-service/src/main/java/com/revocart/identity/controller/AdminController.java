package com.revocart.identity.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.identity.dto.request.CreateStaffUserRequest;
import com.revocart.identity.dto.request.UpdateRolePermissionsRequest;
import com.revocart.identity.dto.request.UpdateUserPermissionsRequest;
import com.revocart.identity.dto.request.UpdateUserStatusRequest;
import com.revocart.identity.dto.response.RolePermissionsResponse;
import com.revocart.identity.dto.response.UserProfileResponse;
import com.revocart.identity.exception.ErrorResponse;
import com.revocart.identity.security.PublicRole;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import com.revocart.identity.service.AdminIdentityService;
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
@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    private final AdminIdentityService adminIdentityService;
    private final RolePermissionService rolePermissionService;

    public AdminController(AdminIdentityService adminIdentityService,
                           RolePermissionService rolePermissionService) {
        this.adminIdentityService = adminIdentityService;
        this.rolePermissionService = rolePermissionService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Staff user created."),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED or ROLE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ROLE_ADMIN and IDENTITY_STAFF_CREATE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "IDENTITY_DUPLICATE_EMAIL_OR_PHONE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAuthority('IDENTITY_STAFF_CREATE')")
    @Operation(summary = "Create staff user")
    @PostMapping("/staff-users")
    public ResponseEntity<UserProfileResponse> createStaffUser(@AuthenticationPrincipal Jwt jwt,
                                                               @Valid @RequestBody CreateStaffUserRequest request) {
        UserProfileResponse response = adminIdentityService.createStaffUser(UUID.fromString(jwt.getSubject()), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Roles and direct grants replaced."),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED, ROLE_NOT_FOUND or PERMISSION_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ROLE_ADMIN and IDENTITY_PERM_MANAGE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "IDENTITY_USER_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "IDENTITY_ADMIN_LOCKOUT_PREVENTED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAuthority('IDENTITY_PERM_MANAGE')")
    @Operation(summary = "Update user permissions")
    @PutMapping("/users/{userId}/permissions")
    public ResponseEntity<UserProfileResponse> updateUserPermissions(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID userId,
            @Valid @RequestBody UpdateUserPermissionsRequest request) {
        return ResponseEntity.ok(
                adminIdentityService.updateUserPermissions(UUID.fromString(jwt.getSubject()), userId, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Account status changed."),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED or IDENTITY_INVALID_STATE_TRANSITION.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ROLE_ADMIN and IDENTITY_USER_STATUS.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "IDENTITY_USER_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "IDENTITY_INVALID_STATE_TRANSITION or IDENTITY_ADMIN_LOCKOUT_PREVENTED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAuthority('IDENTITY_USER_STATUS')")
    @Operation(summary = "Update user status")
    @PostMapping("/users/{userId}/status")
    public ResponseEntity<UserProfileResponse> updateUserStatus(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID userId,
            @Valid @RequestBody UpdateUserStatusRequest request) {
        return ResponseEntity.ok(
                adminIdentityService.updateUserStatus(UUID.fromString(jwt.getSubject()), userId, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Current permission codes for the role."),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED; unknown role code.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ROLE_ADMIN and IDENTITY_ROLE_PERM_READ.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "IDENTITY_ROLE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAuthority('IDENTITY_ROLE_PERM_READ')")
    @Operation(summary = "Get role permissions")
    @GetMapping("/roles/{roleCode}/permissions")
    public ResponseEntity<RolePermissionsResponse> getRolePermissions(@PathVariable PublicRole roleCode) {
        return ResponseEntity.ok(rolePermissionService.getPermissions(roleCode));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Role permissions replaced."),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED or PERMISSION_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ROLE_ADMIN and IDENTITY_ROLE_PERM_MANAGE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "IDENTITY_ROLE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "IDENTITY_ADMIN_LOCKOUT_PREVENTED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAuthority('IDENTITY_ROLE_PERM_MANAGE')")
    @Operation(summary = "Replace role permissions")
    @PutMapping("/roles/{roleCode}/permissions")
    public ResponseEntity<RolePermissionsResponse> replaceRolePermissions(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable PublicRole roleCode,
            @Valid @RequestBody UpdateRolePermissionsRequest request) {
        return ResponseEntity.ok(rolePermissionService.replacePermissions(
                UUID.fromString(jwt.getSubject()), roleCode, request.permissions()));
    }
}
