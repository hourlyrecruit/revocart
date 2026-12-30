package com.revocart.supportnotification.controller;

import com.revocart.supportnotification.dto.response.PageResponse;
import com.revocart.supportnotification.dto.response.TicketSummary;
import com.revocart.supportnotification.security.SecurityConfig;
import com.revocart.supportnotification.service.SupportService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.mockito.ArgumentMatchers.eq;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {SupportController.class, AdminSupportController.class})
@Import(SecurityConfig.class)
class SupportApiSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SupportService supportService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void supportApiRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/support/tickets"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void buyerListsOwnTickets() throws Exception {
        UUID buyerId = UUID.randomUUID();
        when(supportService.listOwn(eq(buyerId), any(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 10, 0, 0, true, true));

        mockMvc.perform(get("/api/v1/support/tickets")
                        .with(jwt().jwt(builder -> builder.subject(buyerId.toString()).claim("roles", List.of("BUYER")))
                                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_BUYER"))))
                .andExpect(status().isOk());
    }

    @Test
    void buyerWithSupportEscalateAuthorityCannotListAdminSupportTickets() throws Exception {
        UUID buyerId = UUID.randomUUID();

        mockMvc.perform(get("/api/v1/admin/support/tickets")
                        .with(jwt().jwt(builder -> builder.subject(buyerId.toString()).claim("roles", List.of("BUYER")))
                                .authorities(
                                        new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_BUYER"),
                                        new org.springframework.security.core.authority.SimpleGrantedAuthority("SUPPORT_ESCALATE"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminWithSupportEscalateAuthorityCanListAdminSupportTickets() throws Exception {
        UUID adminId = UUID.randomUUID();
        when(supportService.listAdmin(any(), any(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, true, true));

        mockMvc.perform(get("/api/v1/admin/support/tickets")
                        .with(jwt().jwt(builder -> builder.subject(adminId.toString()).claim("roles", List.of("ADMIN")))
                                .authorities(
                                        new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_ADMIN"),
                                        new org.springframework.security.core.authority.SimpleGrantedAuthority("SUPPORT_ESCALATE"))))
                .andExpect(status().isOk());
    }
}
