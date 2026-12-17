package com.revocart.reporting.controller;

import com.revocart.reporting.dto.AnalyticsDtos.OperationalMetrics;
import com.revocart.reporting.dto.AnalyticsDtos.ReconciledFinancialMetrics;
import com.revocart.reporting.dto.AnalyticsDtos.SalesSummaryResponse;
import com.revocart.reporting.exception.GlobalExceptionHandler;
import com.revocart.reporting.exception.ReportingException;
import com.revocart.reporting.exception.ReportingExceptionHandler;
import com.revocart.reporting.security.SecurityConfig;
import com.revocart.reporting.service.AnalyticsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AnalyticsController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, ReportingExceptionHandler.class})
class AnalyticsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private AnalyticsService analyticsService;

    private static org.springframework.test.web.servlet.request.RequestPostProcessor admin(String permission) {
        return jwt().jwt(b -> b.subject("11111111-1111-1111-1111-111111111111"))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"), new SimpleGrantedAuthority(permission));
    }

    @Test
    void salesSummaryKeepsOperationalAndReconciledSeparate() throws Exception {
        when(analyticsService.sales(any(), any(), any())).thenReturn(new SalesSummaryResponse(
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), "INR",
                new OperationalMetrics(10, new BigDecimal("5000.00"), 1),
                new ReconciledFinancialMetrics(new BigDecimal("4500.00"), new BigDecimal("500.00"),
                        new BigDecimal("4000.00")), List.of()));

        mockMvc.perform(get("/api/v1/admin/analytics/sales/summary").with(admin("ANALYTICS_SALES_READ")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.operationalMetrics.ordersPlacedCount").value(10))
                .andExpect(jsonPath("$.reconciledFinancialMetrics.netReconciledRevenue").value(4000.00));
    }

    @Test
    void missingPermissionIsForbidden() throws Exception {
        mockMvc.perform(get("/api/v1/admin/analytics/sales/summary").with(admin("ANALYTICS_SUPPORT_READ")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void anonymousIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/admin/analytics/sales/summary")).andExpect(status().isUnauthorized());
    }

    @Test
    void businessErrorUsesStandardErrorBody() throws Exception {
        when(analyticsService.sales(any(), any(), any())).thenThrow(
                ReportingException.badRequest("INVALID_DATE_RANGE", "fromDate must not be after toDate."));

        mockMvc.perform(get("/api/v1/admin/analytics/sales/summary").with(admin("ANALYTICS_SALES_READ")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_DATE_RANGE"));
    }

    @Test
    void badDateParameterIsBadRequest() throws Exception {
        mockMvc.perform(get("/api/v1/admin/analytics/sales/summary?fromDate=nope")
                        .with(admin("ANALYTICS_SALES_READ")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));
    }
}
