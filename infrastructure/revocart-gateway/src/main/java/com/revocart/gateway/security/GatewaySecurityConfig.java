package com.revocart.gateway.security;

import com.revocart.gateway.config.CorrelationIdWebFilter;
import com.revocart.gateway.config.RevocartGatewayProperties;
import com.revocart.gateway.exception.GatewayErrorWriter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebFluxSecurity
public class GatewaySecurityConfig {

    private final RevocartGatewayProperties gatewayProperties;
    private final GatewayErrorWriter errorWriter;

    public GatewaySecurityConfig(RevocartGatewayProperties gatewayProperties, GatewayErrorWriter errorWriter) {
        this.gatewayProperties = gatewayProperties;
        this.errorWriter = errorWriter;
    }

    @Bean
    public SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http) {
        return http
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .authorizeExchange(exchanges -> exchanges
                        .pathMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .pathMatchers("/actuator/health/**", "/actuator/info").permitAll()
                        .pathMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .pathMatchers("/api/v1/auth/logout").authenticated()
                        .pathMatchers("/api/v1/auth/**").permitAll()
                        .pathMatchers(HttpMethod.GET,
                                "/api/v1/categories/**",
                                "/api/v1/brands/**",
                                "/api/v1/products/**",
                                "/api/v1/search/**",
                                "/api/v1/pricing/products/**",
                                "/api/v1/stores/**",
                                "/api/v1/inventory/availability/**",
                                "/api/v1/homepage/**",
                                "/api/v1/media/*/content",
                                "/api/v1/recommendations/**"
                        ).permitAll()
                        .pathMatchers("/api/v1/webhooks/**").permitAll()
                        .pathMatchers("/api/v1/internal/**").denyAll()
                        .pathMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .pathMatchers(
                                "/api/v1/selling-requests/**",
                                "/api/v1/selling-payments/**",
                                "/api/v1/carts/**",
                                "/api/v1/checkout/**",
                                "/api/v1/orders/**",
                                "/api/v1/payments/**",
                                "/api/v1/notifications/**",
                                "/api/v1/support/**",
                                "/api/v1/returns/**",
                                "/api/v1/warranty/**",
                                "/api/v1/wishlist/**"
                        ).hasAnyRole("ADMIN", "BUYER")
                        .anyExchange().authenticated()
                )
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(new RevocartJwtAuthenticationConverter()))
                        .authenticationEntryPoint((exchange, ex) ->
                                errorWriter.write(exchange, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required."))
                        .accessDeniedHandler((exchange, ex) ->
                                errorWriter.write(exchange, HttpStatus.FORBIDDEN, "FORBIDDEN", "Access denied."))
                )
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((exchange, ex) ->
                                errorWriter.write(exchange, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required."))
                        .accessDeniedHandler((exchange, ex) ->
                                errorWriter.write(exchange, HttpStatus.FORBIDDEN, "FORBIDDEN", "Access denied."))
                )
                .build();
    }

    @Bean
    @ConditionalOnMissingBean
    public ReactiveJwtDecoder reactiveJwtDecoder(
            @Value("${revocart.security.jwt.jwk-set-uri:http://localhost:8081/api/v1/auth/.well-known/jwks.json}") String jwkSetUri
    ) {
        // Lazy JWKS resolution avoids blocking Gateway startup before Identity Service is online.
        return NimbusReactiveJwtDecoder.withJwkSetUri(jwkSetUri).build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(gatewayProperties.getSecurity().getAllowedOriginPatterns());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setExposedHeaders(List.of(
                CorrelationIdWebFilter.CORRELATION_ID_HEADER,
                "X-RateLimit-Limit",
                "X-RateLimit-Remaining",
                "Retry-After"
        ));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
