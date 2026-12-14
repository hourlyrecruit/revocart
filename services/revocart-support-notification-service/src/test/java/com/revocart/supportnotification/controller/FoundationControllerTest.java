package com.revocart.supportnotification.controller;

import com.revocart.supportnotification.exception.GlobalExceptionHandler;
import com.revocart.supportnotification.security.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = FoundationControllerTest.DummySecuredController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, FoundationControllerTest.DummySecuredController.class})
class FoundationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void unauthenticatedRequestToProtectedEndpointReturnsStructured401() throws Exception {
        mockMvc.perform(get("/api/v1/foundation-check").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @RestController
    static class DummySecuredController {
        @GetMapping("/api/v1/foundation-check")
        String check() {
            return "ok";
        }
    }
}
