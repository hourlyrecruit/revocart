package com.revocart.supportnotification.security;

import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class CorsOriginPatternTest {

    @Test
    void acceptsLocalhostAndConfiguredNgrokOrigin() {
        SecurityConfig securityConfig = new SecurityConfig(new ObjectMapper());
        ReflectionTestUtils.setField(securityConfig, "allowedOriginPatterns",
                "http://localhost:*,https://landslide-crinkly-glisten.ngrok-free.dev");
        CorsConfigurationSource source = securityConfig.corsConfigurationSource();

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/");
        CorsConfiguration config = source.getCorsConfiguration(request);

        assertThat(config.checkOrigin("http://localhost:3000")).isNotNull();
        assertThat(config.checkOrigin("https://landslide-crinkly-glisten.ngrok-free.dev")).isNotNull();
    }

    @Test
    void rejectsUnconfiguredOrigin() {
        SecurityConfig securityConfig = new SecurityConfig(new ObjectMapper());
        ReflectionTestUtils.setField(securityConfig, "allowedOriginPatterns",
                "http://localhost:*,https://landslide-crinkly-glisten.ngrok-free.dev");
        CorsConfigurationSource source = securityConfig.corsConfigurationSource();

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/");
        CorsConfiguration config = source.getCorsConfiguration(request);

        assertThat(config.checkOrigin("https://evil.example")).isNull();
    }

    @Test
    void trimsWhitespaceAndSupportsCommaSeparatedOrigins() {
        SecurityConfig securityConfig = new SecurityConfig(new ObjectMapper());
        ReflectionTestUtils.setField(securityConfig, "allowedOriginPatterns",
                " http://localhost:* , https://landslide-crinkly-glisten.ngrok-free.dev ");
        CorsConfigurationSource source = securityConfig.corsConfigurationSource();

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/");
        CorsConfiguration config = source.getCorsConfiguration(request);

        assertThat(config.checkOrigin("https://landslide-crinkly-glisten.ngrok-free.dev")).isNotNull();
    }
}
