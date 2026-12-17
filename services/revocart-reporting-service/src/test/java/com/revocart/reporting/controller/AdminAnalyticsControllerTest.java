package com.revocart.reporting.controller;

import com.revocart.reporting.dto.response.Overview;
import com.revocart.reporting.dto.response.Section;
import com.revocart.reporting.exception.GlobalExceptionHandler;
import com.revocart.reporting.security.SecurityConfig;
import com.revocart.reporting.service.ReportingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AdminAnalyticsController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class AdminAnalyticsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ReportingService reportingService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void analyticsRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/admin/analytics/overview"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void buyerCannotReadAdminAnalyticsOrReports() throws Exception {
        mockMvc.perform(get("/api/v1/admin/analytics/overview")
                        .with(token(UUID.randomUUID(), "BUYER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/reports/overview")
                        .with(token(UUID.randomUUID(), "BUYER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanReadAggregatedOverview() throws Exception {
        Section customers = new Section(
                "identity-service", "customers", true, Map.of("buyers", 4), null, null);
        when(reportingService.overview()).thenReturn(new Overview(
                Instant.parse("2026-01-01T00:00:00Z"), false, Map.of("customers", customers)));

        mockMvc.perform(get("/api/v1/admin/analytics/overview")
                        .with(token(UUID.randomUUID(), "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.degraded").value(false))
                .andExpect(jsonPath("$.sections.customers.available").value(true))
                .andExpect(jsonPath("$.sections.customers.data.buyers").value(4));
    }

    private RequestPostProcessor token(UUID userId, String role) {
        List<org.springframework.security.core.authority.SimpleGrantedAuthority> authorities = role.equals("ADMIN")
                ? List.of(new SimpleGrantedAuthority("ROLE_ADMIN"),
                        new SimpleGrantedAuthority("ANALYTICS_SALES_READ"),
                        new SimpleGrantedAuthority("ANALYTICS_INVENTORY_READ"),
                        new SimpleGrantedAuthority("ANALYTICS_REPAIR_READ"),
                        new SimpleGrantedAuthority("ANALYTICS_SUPPORT_READ"),
                        new SimpleGrantedAuthority("ANALYTICS_FINANCE_READ"),
                        new SimpleGrantedAuthority("REPORT_EXPORT"),
                        new SimpleGrantedAuthority("REPORT_READ"))
                : List.of(new SimpleGrantedAuthority("ROLE_BUYER"));
        return jwt()
                .jwt(builder -> builder.subject(userId.toString()).claim("roles", List.of(role)))
                .authorities(authorities.toArray(new org.springframework.security.core.authority.SimpleGrantedAuthority[0]));
    }
}
