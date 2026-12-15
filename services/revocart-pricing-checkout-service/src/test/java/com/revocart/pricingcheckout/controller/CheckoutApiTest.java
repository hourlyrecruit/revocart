package com.revocart.pricingcheckout.controller;

import com.revocart.pricingcheckout.dto.response.CheckoutResponse;
import com.revocart.pricingcheckout.dto.response.CheckoutSummary;
import com.revocart.pricingcheckout.exception.GlobalExceptionHandler;
import com.revocart.pricingcheckout.security.CallerIdentity;
import com.revocart.pricingcheckout.security.SecurityConfig;
import com.revocart.pricingcheckout.service.CheckoutService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = CheckoutController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, CallerIdentity.class})
class CheckoutApiTest {
    @Autowired private MockMvc mockMvc;
    @MockitoBean private CheckoutService checkoutService;

    @Test
    void confirmRequiresIdempotencyKey() throws Exception {
        mockMvc.perform(post("/api/v1/checkout/confirm")
                        .with(jwt().authorities(() -> "ROLE_BUYER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRequest()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void buyerIdComesFromAuthenticatedJwtAndConfirmReturnsServiceResult() throws Exception {
        UUID buyerId = UUID.randomUUID();
        var response = new CheckoutResponse(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "gateway-ref", "AWAITING_PAYMENT",
                new CheckoutSummary(new BigDecimal("100"), BigDecimal.ZERO, BigDecimal.ZERO,
                        BigDecimal.ZERO, new BigDecimal("100"), "INR"), Instant.now());
        when(checkoutService.confirm(eq(buyerId), eq("try-1"), any())).thenReturn(response);
        mockMvc.perform(post("/api/v1/checkout/confirm")
                        .with(jwt().jwt(token -> token.subject(buyerId.toString()).claim("userId", buyerId.toString()))
                                .authorities(() -> "ROLE_BUYER"))
                        .header("Idempotency-Key", "try-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRequest()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AWAITING_PAYMENT"));
        verify(checkoutService).confirm(eq(buyerId), eq("try-1"), any());
    }

    @Test
    void anonymousBuyerCannotReadCartEndpoints() throws Exception {
        mockMvc.perform(post("/api/v1/checkout/preview")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRequest()))
                .andExpect(status().isUnauthorized());
    }

    private static String validRequest() {
        return """
                {"couponCode":null,"fullName":"Buyer","addressLine1":"123 Main","addressLine2":null,
                 "city":"Pune","state":"MH","postalCode":"411001","countryCode":"IN","phone":null}
                """;
    }
}
