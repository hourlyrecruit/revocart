package com.revocart.operations.controller;

import com.revocart.operations.dto.response.PageResponse;
import com.revocart.operations.exception.GlobalExceptionHandler;
import com.revocart.operations.security.SecurityConfig;
import com.revocart.operations.service.AcquisitionReportService;
import com.revocart.operations.service.SellingRequestService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        SellingRequestController.class,
        AdminSellingRequestController.class,
        InternalSellingRequestController.class
})
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class SellingRequestApiSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SellingRequestService sellingRequestService;

    @MockitoBean
    private AcquisitionReportService acquisitionReportService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void sellingApiRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/selling-requests"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminCannotUseCustomerSellingEndpoints() throws Exception {
        mockMvc.perform(get("/api/v1/selling-requests")
                        .with(token(UUID.randomUUID(), "ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    void buyerCannotUseAdminSellingEndpoints() throws Exception {
        mockMvc.perform(get("/api/v1/admin/selling-requests")
                        .with(token(UUID.randomUUID(), "BUYER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void buyerListsOnlyOwnSellingRequests() throws Exception {
        UUID buyerId = UUID.randomUUID();
        when(sellingRequestService.listOwn(eq(buyerId), any(), any(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(
                        List.of(), 0, 10, 0, 0, true, true));

        mockMvc.perform(get("/api/v1/selling-requests")
                        .with(token(buyerId, "BUYER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void adminCanListAcquisitionRequests() throws Exception {
        when(sellingRequestService.listAdmin(any(), any(), any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(
                        List.of(), 0, 20, 0, 0, true, true));

        mockMvc.perform(get("/api/v1/admin/selling-requests")
                        .with(token(UUID.randomUUID(), "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void buyerCanDeleteOwnAttachment() throws Exception {
        UUID buyerId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        UUID attachmentId = UUID.randomUUID();
        mockMvc.perform(delete("/api/v1/selling-requests/" + requestId + "/attachments/" + attachmentId)
                        .with(token(buyerId, "BUYER")))
                .andExpect(status().isNoContent());
        verify(sellingRequestService).deleteAttachment(buyerId, "BUYER", requestId, attachmentId);
    }

    @Test
    void adminCanDeleteAttachment() throws Exception {
        UUID adminId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        UUID attachmentId = UUID.randomUUID();
        mockMvc.perform(delete("/api/v1/admin/selling-requests/" + requestId + "/attachments/" + attachmentId)
                        .with(token(adminId, "ADMIN")))
                .andExpect(status().isNoContent());
        verify(sellingRequestService).deleteAttachment(adminId, "ADMIN", requestId, attachmentId);
    }

    @Test
    void attachmentDeleteRequiresAuthentication() throws Exception {
        mockMvc.perform(delete("/api/v1/selling-requests/" + UUID.randomUUID() + "/attachments/" + UUID.randomUUID()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminCannotUseCustomerAttachmentDelete() throws Exception {
        mockMvc.perform(delete("/api/v1/selling-requests/" + UUID.randomUUID() + "/attachments/" + UUID.randomUUID())
                        .with(token(UUID.randomUUID(), "ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    void internalStatsRequireInternalToken() throws Exception {
        mockMvc.perform(get("/internal/v1/selling-requests/stats"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(sellingRequestService);

        when(sellingRequestService.stats()).thenReturn(Map.of("totalRequests", 0));
        mockMvc.perform(get("/internal/v1/selling-requests/stats")
                        .header("X-Internal-Token", "revocart-local-internal-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRequests").value(0));
    }

    private RequestPostProcessor token(UUID userId, String role) {
        List<org.springframework.security.core.authority.SimpleGrantedAuthority> authorities = role.equals("ADMIN")
                ? List.of(new SimpleGrantedAuthority("ROLE_ADMIN"),
                        new SimpleGrantedAuthority("STORE_MANAGE"),
                        new SimpleGrantedAuthority("WORKFORCE_MANAGE"),
                        new SimpleGrantedAuthority("WORKFORCE_SCHEDULE"),
                        new SimpleGrantedAuthority("REPAIR_ASSIGN"),
                        new SimpleGrantedAuthority("REPAIR_DIAGNOSE"),
                        new SimpleGrantedAuthority("REPAIR_QC"))
                : List.of(new SimpleGrantedAuthority("ROLE_BUYER"));
        return jwt()
                .jwt(builder -> builder.subject(userId.toString()).claim("roles", List.of(role)))
                .authorities(authorities.toArray(new org.springframework.security.core.authority.SimpleGrantedAuthority[0]));
    }
}
