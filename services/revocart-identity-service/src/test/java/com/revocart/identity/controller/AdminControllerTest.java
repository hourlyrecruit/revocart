package com.revocart.identity.controller;

import com.revocart.identity.dto.request.CreateStaffUserRequest;
import com.revocart.identity.dto.request.UpdateUserStatusRequest;
import com.revocart.identity.dto.response.PermissionResponse;
import com.revocart.identity.dto.response.RolePermissionsResponse;
import com.revocart.identity.dto.response.UserProfileResponse;
import com.revocart.identity.entity.AccountStatus;
import com.revocart.identity.exception.GlobalExceptionHandler;
import com.revocart.identity.security.PublicRole;
import com.revocart.identity.security.SecurityConfig;
import com.revocart.identity.service.AdminIdentityService;
import com.revocart.identity.service.PermissionGroupService;
import com.revocart.identity.service.RolePermissionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AdminController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class AdminControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private AdminIdentityService adminIdentityService;

    @MockitoBean
    private RolePermissionService rolePermissionService;

    @MockitoBean
    private PermissionGroupService permissionGroupService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void staffUserCreationRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/v1/admin/staff-users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(staffUserJson()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void nonAdminCallerIsForbidden() throws Exception {
        mockMvc.perform(post("/api/v1/admin/staff-users")
                        .with(jwt().jwt(builder -> builder.subject(UUID.randomUUID().toString())
                                        .claim("roles", List.of("BUYER")))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(staffUserJson()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void adminWithoutRequiredPermissionIsForbidden() throws Exception {
        mockMvc.perform(post("/api/v1/admin/staff-users")
                        .with(adminToken(UUID.randomUUID(), "IDENTITY_USER_STATUS"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(staffUserJson()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void adminCreatesStaffUserAndReceives201() throws Exception {
        UUID adminId = UUID.randomUUID();
        UUID staffId = UUID.randomUUID();
        when(adminIdentityService.createStaffUser(eq(adminId), any(CreateStaffUserRequest.class)))
                .thenReturn(profile(staffId, true, AccountStatus.ACTIVE));

        mockMvc.perform(post("/api/v1/admin/staff-users")
                        .with(adminToken(adminId, "IDENTITY_STAFF_CREATE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(staffUserJson()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value(staffId.toString()))
                .andExpect(jsonPath("$.isInternalStaff").value(true));
    }

    @Test
    void adminSuspendsUserWithStatusPermission() throws Exception {
        UUID adminId = UUID.randomUUID();
        UUID targetId = UUID.randomUUID();
        when(adminIdentityService.updateUserStatus(eq(adminId), eq(targetId), any(UpdateUserStatusRequest.class)))
                .thenReturn(profile(targetId, false, AccountStatus.SUSPENDED));

        mockMvc.perform(post("/api/v1/admin/users/{userId}/status", targetId)
                        .with(adminToken(adminId, "IDENTITY_USER_STATUS"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "targetStatus", "SUSPENDED",
                                "reason", "Security review"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountStatus").value("SUSPENDED"));

        verify(adminIdentityService).updateUserStatus(eq(adminId), eq(targetId), any(UpdateUserStatusRequest.class));
    }

    @Test
    void statusChangeWithoutReasonReturns400() throws Exception {
        mockMvc.perform(post("/api/v1/admin/users/{userId}/status", UUID.randomUUID())
                        .with(adminToken(UUID.randomUUID(), "IDENTITY_USER_STATUS"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetStatus\":\"SUSPENDED\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void assigningPermissionGroupToBuyerReturns400() throws Exception {
        UUID adminId = UUID.randomUUID();
        UUID buyerId = UUID.randomUUID();
        UUID groupId = UUID.randomUUID();
        org.mockito.Mockito.doThrow(new com.revocart.identity.exception.IdentityException(
                        org.springframework.http.HttpStatus.BAD_REQUEST,
                        "BUYER_PERMISSION_NOT_ALLOWED",
                        "Buyers cannot be granted permission groups."))
                .when(permissionGroupService).assignGroupToUser(buyerId, groupId, adminId);

        mockMvc.perform(post("/api/v1/admin/users/{userId}/permission-groups/{groupId}", buyerId, groupId)
                        .with(adminToken(adminId, "IDENTITY_PERM_MANAGE")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BUYER_PERMISSION_NOT_ALLOWED"));

        verify(permissionGroupService).assignGroupToUser(buyerId, groupId, adminId);
    }

    @Test
    void rolePermissionsAreReadableWithRoleReadPermission() throws Exception {
        when(rolePermissionService.getPermissions(PublicRole.ADMIN)).thenReturn(new RolePermissionsResponse(
                PublicRole.ADMIN, List.of("IDENTITY_STAFF_CREATE", "IDENTITY_ROLE_PERM_READ")));

        mockMvc.perform(get("/api/v1/admin/roles/ADMIN/permissions")
                        .with(adminToken(UUID.randomUUID(), "IDENTITY_ROLE_PERM_READ")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.permissions[0]").value("IDENTITY_STAFF_CREATE"));
    }

    @Test
    void permissionCatalogueReturnsAllEntriesWithRoleReadPermission() throws Exception {
        when(permissionGroupService.listPermissions()).thenReturn(List.of(
                new PermissionResponse("IDENTITY_USER_READ", "Read Users", "M01", "View user information"),
                new PermissionResponse("ORDER_READ", "Read Orders", "M06", "Read buyer orders")));

        mockMvc.perform(get("/api/v1/admin/permissions")
                        .with(adminToken(UUID.randomUUID(), "IDENTITY_ROLE_PERM_READ")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].code").value("IDENTITY_USER_READ"))
                .andExpect(jsonPath("$[0].name").value("Read Users"))
                .andExpect(jsonPath("$[0].moduleScope").value("M01"))
                .andExpect(jsonPath("$[0].description").value("View user information"));
    }

    @Test
    void permissionCatalogueRequiresRoleReadPermission() throws Exception {
        mockMvc.perform(get("/api/v1/admin/permissions")
                        .with(adminToken(UUID.randomUUID(), "IDENTITY_USER_STATUS")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void rolePermissionManagementRequiresManagePermission() throws Exception {
        mockMvc.perform(put("/api/v1/admin/roles/ADMIN/permissions")
                        .with(adminToken(UUID.randomUUID(), "IDENTITY_ROLE_PERM_READ"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"permissions\":[\"IDENTITY_STAFF_CREATE\"]}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void unknownRoleCodeReturns400() throws Exception {
        mockMvc.perform(get("/api/v1/admin/roles/SUPERUSER/permissions")
                        .with(adminToken(UUID.randomUUID(), "IDENTITY_ROLE_PERM_READ")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    private RequestPostProcessor adminToken(UUID adminId, String permissionCode) {
        return jwt()
                .jwt(builder -> builder.subject(adminId.toString())
                        .claim("roles", List.of("ADMIN"))
                        .claim("permissions", List.of(permissionCode)))
                .authorities(
                        new SimpleGrantedAuthority("ROLE_ADMIN"),
                        new SimpleGrantedAuthority(permissionCode));
    }

    private String staffUserJson() throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "fullName", "Tech One",
                "email", "tech@example.com",
                "temporaryPassword", "TempPass!123"));
    }

    private UserProfileResponse profile(UUID userId, boolean internalStaff, AccountStatus status) {
        return new UserProfileResponse(
                userId,
                "Tech One",
                "tech@example.com",
                null,
                status,
                internalStaff,
                List.of(),
                List.of(),
                Instant.parse("2026-01-01T00:00:00Z")
        );
    }
}
