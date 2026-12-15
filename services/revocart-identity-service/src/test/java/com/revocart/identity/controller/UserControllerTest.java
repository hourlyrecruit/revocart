package com.revocart.identity.controller;

import com.revocart.identity.dto.response.UserProfileResponse;
import com.revocart.identity.entity.AccountStatus;
import com.revocart.identity.exception.GlobalExceptionHandler;
import com.revocart.identity.exception.IdentityException;
import com.revocart.identity.security.SecurityConfig;
import com.revocart.identity.service.UserProfileService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = UserController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class UserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserProfileService userProfileService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void profileRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void profileReturnsCallerSummaryForTokenSubject() throws Exception {
        UUID userId = UUID.randomUUID();
        when(userProfileService.getProfile(userId)).thenReturn(new UserProfileResponse(
                userId,
                "Aarav Sharma",
                "aarav@example.com",
                "+919876543210",
                AccountStatus.ACTIVE,
                false,
                List.of("BUYER"),
                List.of(new UserProfileResponse.PermissionGrantResponse("ORDER_READ", null)),
                Instant.parse("2026-01-01T00:00:00Z")
        ));

        mockMvc.perform(get("/api/v1/users/me")
                        .with(jwt().jwt(builder -> builder.subject(userId.toString())
                                .claim("roles", List.of("BUYER")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(userId.toString()))
                .andExpect(jsonPath("$.accountStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.roles[0]").value("BUYER"))
                .andExpect(jsonPath("$.permissions[0].code").value("ORDER_READ"));

        verify(userProfileService).getProfile(eq(userId));
    }

    @Test
    void profileForMissingUserReturns404() throws Exception {
        UUID userId = UUID.randomUUID();
        when(userProfileService.getProfile(userId)).thenThrow(
                new IdentityException(HttpStatus.NOT_FOUND, "IDENTITY_USER_NOT_FOUND", "User account not found."));

        mockMvc.perform(get("/api/v1/users/me")
                        .with(jwt().jwt(builder -> builder.subject(userId.toString()))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("IDENTITY_USER_NOT_FOUND"));
    }
}
