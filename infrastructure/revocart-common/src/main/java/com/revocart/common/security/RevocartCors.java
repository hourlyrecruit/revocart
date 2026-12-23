package com.revocart.common.security;

import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * Shared CORS helpers for RevoCart business services.
 *
 * <p>Centralizes the comma-separated, trimmed origin-pattern parsing and the
 * {@link CorsConfigurationSource} construction that was previously duplicated
 * verbatim in every service's {@code SecurityConfig}.
 */
public final class RevocartCors {

    private static final String DEFAULT_ORIGIN_PATTERN = "http://localhost:*";
    private static final String CORRELATION_ID_HEADER = "X-Correlation-Id";

    private RevocartCors() {
    }

    /**
     * Parses a comma-separated list of origin patterns, trimming whitespace and
     * dropping blank entries. Falls back to {@code http://localhost:*} when the
     * result is empty.
     */
    public static List<String> parseAllowedOriginPatterns(String raw) {
        List<String> origins = java.util.Arrays.stream((raw == null ? "" : raw).split(","))
                .map(String::trim)
                .filter(value -> !value.isBlank())
                .toList();
        return origins.isEmpty() ? List.of(DEFAULT_ORIGIN_PATTERN) : origins;
    }

    /**
     * Builds a {@link CorsConfigurationSource} registered for {@code /**} using
     * the given raw (possibly comma-separated) allowed origin patterns.
     */
    public static CorsConfigurationSource createSource(String rawAllowedOrigins) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(parseAllowedOriginPatterns(rawAllowedOrigins));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setExposedHeaders(List.of(CORRELATION_ID_HEADER));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}