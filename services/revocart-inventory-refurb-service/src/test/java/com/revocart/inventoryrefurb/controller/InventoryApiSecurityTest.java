package com.revocart.inventoryrefurb.controller;

import com.revocart.inventoryrefurb.dto.response.AvailabilityResponse;
import com.revocart.inventoryrefurb.dto.response.InventoryStatsResponse;
import com.revocart.inventoryrefurb.dto.response.SupplierReceiptResponse;
import com.revocart.inventoryrefurb.exception.GlobalExceptionHandler;
import com.revocart.inventoryrefurb.security.SecurityConfig;
import com.revocart.inventoryrefurb.service.InventoryService;
import com.revocart.inventoryrefurb.service.InventoryStockService;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        AdminInventoryController.class,
        InventoryAvailabilityController.class,
        InternalInventoryController.class
})
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class InventoryApiSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private InventoryService inventoryService;

    @MockitoBean
    private InventoryStockService inventoryStockService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void unauthenticatedAdminInventoryRequestIsRejectedWith401() throws Exception {
        mockMvc.perform(get("/api/v1/admin/inventory/devices"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void buyerCannotCreateOrModifyInventory() throws Exception {
        mockMvc.perform(post("/api/v1/admin/inventory/supplier-stock")
                        .with(token(UUID.randomUUID(), "BUYER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"supplierName":"Vendor","items":[{"brand":"Samsung","model":"S24",
                                "deviceCategory":"Mobile","quantity":1}]}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(get("/api/v1/admin/inventory/devices")
                        .with(token(UUID.randomUUID(), "BUYER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanCreateSupplierStock() throws Exception {
        UUID adminId = UUID.randomUUID();
        when(inventoryService.createSupplierStock(eq(adminId), any()))
                .thenReturn(new SupplierReceiptResponse(
                        UUID.randomUUID(), "SUP-20260101-ABC", "Vendor", null, UUID.randomUUID(),
                        1, List.of(UUID.randomUUID()), Instant.now()));

        mockMvc.perform(post("/api/v1/admin/inventory/supplier-stock")
                        .with(token(adminId, "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"supplierName":"Vendor","items":[{"brand":"Samsung","model":"S24",
                                "deviceCategory":"Mobile","quantity":1,"conditionGrade":"NEW"}]}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.supplierName").value("Vendor"))
                .andExpect(jsonPath("$.totalUnits").value(1));
    }

    @Test
    void availabilityIsPubliclyReadable() throws Exception {
        UUID productId = UUID.randomUUID();
        when(inventoryStockService.availability(productId, null))
                .thenReturn(new AvailabilityResponse(
                        productId, null, 2, 0, 3, 0, 0, 3, 0, 3, "QUANTITY", true));

        mockMvc.perform(get("/api/v1/inventory/availability/{id}", productId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.catalogProductId").value(productId.toString()))
                .andExpect(jsonPath("$.availableUnits").value(2))
                .andExpect(jsonPath("$.purchasable").value(true));
    }

    @Test
    void internalEndpointsRequireInternalToken() throws Exception {
        mockMvc.perform(get("/internal/v1/inventory/stats"))
                .andExpect(status().isForbidden());

        when(inventoryService.stats()).thenReturn(new InventoryStatsResponse(
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                BigDecimal.ZERO, BigDecimal.ZERO, 0, 0, 0, 0, Map.of()));
        mockMvc.perform(get("/internal/v1/inventory/stats")
                        .header("X-Internal-Token", "revocart-local-internal-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalDevices").value(0));
    }

    @Test
    void internalAcquiredDeviceIntakeAcceptsValidToken() throws Exception {
        when(inventoryService.intakeAcquiredDeviceInternal(any())).thenReturn(null);
        mockMvc.perform(post("/internal/v1/inventory/acquired-devices")
                        .header("X-Internal-Token", "revocart-local-internal-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sellingRequestId":"%s","brand":"Apple","model":"iPhone 14",
                                "acquisitionCost":25000,"customerId":"%s"}
                                """.formatted(UUID.randomUUID(), UUID.randomUUID())))
                .andExpect(status().isCreated());
    }

    private RequestPostProcessor token(UUID userId, String role) {
        List<org.springframework.security.core.authority.SimpleGrantedAuthority> authorities = role.equals("ADMIN")
                ? List.of(new SimpleGrantedAuthority("ROLE_ADMIN"),
                        new SimpleGrantedAuthority("INVENTORY_ADJUST"),
                        new SimpleGrantedAuthority("INVENTORY_TRANSFER"),
                        new SimpleGrantedAuthority("REFURB_INTAKE"),
                        new SimpleGrantedAuthority("REFURB_TECH"),
                        new SimpleGrantedAuthority("QUALITY_APPROVE"))
                : List.of(new SimpleGrantedAuthority("ROLE_BUYER"));
        return jwt()
                .jwt(builder -> builder.subject(userId.toString()).claim("roles", List.of(role)))
                .authorities(authorities.toArray(new org.springframework.security.core.authority.SimpleGrantedAuthority[0]));
    }
}
