package com.revocart.pricingcheckout.controller;

import com.revocart.pricingcheckout.service.PricingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class InternalPricingControllerTest {

    private static final String INTERNAL_TOKEN = "pricing-test-internal-token";

    private PricingService pricingService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        pricingService = mock(PricingService.class);
        mockMvc = MockMvcBuilders
                .standaloneSetup(new InternalPricingController(pricingService, INTERNAL_TOKEN))
                .build();
    }

    @Test
    void gstConfigurationIsServedOnInternalPath() throws Exception {
        mockMvc.perform(get("/internal/v1/pricing/gst-configuration")
                        .header("X-Internal-Token", INTERNAL_TOKEN))
                .andExpect(status().isOk());

        verify(pricingService).getGstRegistration();
    }

    @Test
    void taxConfigurationsAreServedOnInternalPath() throws Exception {
        mockMvc.perform(get("/internal/v1/pricing/tax-configurations")
                        .header("X-Internal-Token", INTERNAL_TOKEN))
                .andExpect(status().isOk());

        verify(pricingService).listTaxConfigurations();
    }

    @Test
    void oldPrefixedInternalPathIsNotMapped() throws Exception {
        mockMvc.perform(get("/api/v1/internal/v1/pricing/gst-configuration")
                        .header("X-Internal-Token", INTERNAL_TOKEN))
                .andExpect(status().isNotFound());
    }
}
