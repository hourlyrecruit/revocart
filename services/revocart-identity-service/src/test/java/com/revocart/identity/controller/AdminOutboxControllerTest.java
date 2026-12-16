package com.revocart.identity.controller;

import com.revocart.identity.dto.response.OutboxEventSummaryResponse;
import com.revocart.identity.dto.response.OutboxReplayResponse;
import com.revocart.identity.security.SecurityConfig;
import com.revocart.identity.service.OutboxAdminService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.ObjectMapper;

import org.springframework.data.domain.PageImpl;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AdminOutboxController.class)
@Import({SecurityConfig.class, com.revocart.identity.exception.GlobalExceptionHandler.class})
class AdminOutboxControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private OutboxAdminService outboxAdminService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void listingRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/admin/outbox-events/failed"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void listingRequiresOutboxReadPermission() throws Exception {
        mockMvc.perform(get("/api/v1/admin/outbox-events/failed")
                        .with(adminToken(UUID.randomUUID(), "IDENTITY_USER_STATUS")))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminWithReadPermissionCanListFailedEvents() throws Exception {
        when(outboxAdminService.listFailedEvents(any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of()));

        mockMvc.perform(get("/api/v1/admin/outbox-events/failed")
                        .with(adminToken(UUID.randomUUID(), "IDENTITY_OUTBOX_READ")))
                .andExpect(status().isOk());
    }

    @Test
    void replayRequiresReplayPermission() throws Exception {
        mockMvc.perform(post("/api/v1/admin/outbox-events/{id}/replay", UUID.randomUUID())
                        .with(adminToken(UUID.randomUUID(), "IDENTITY_OUTBOX_READ"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminWithReplayPermissionCanReplay() throws Exception {
        UUID eventId = UUID.randomUUID();
        when(outboxAdminService.replayFailedEvent(any(), any(), any()))
                .thenReturn(new OutboxReplayResponse(eventId, "FAILED", "PENDING", "SUCCESS", Instant.now()));

        mockMvc.perform(post("/api/v1/admin/outbox-events/{id}/replay", eventId)
                        .with(adminToken(UUID.randomUUID(), "IDENTITY_OUTBOX_REPLAY"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventId").value(eventId.toString()));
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
}