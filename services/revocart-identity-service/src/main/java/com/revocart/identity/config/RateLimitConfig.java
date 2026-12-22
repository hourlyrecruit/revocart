package com.revocart.identity.config;

import com.revocart.identity.security.AuthRateLimitFilter;
import com.revocart.identity.security.AuthRateLimiter;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import tools.jackson.databind.ObjectMapper;

@Configuration
public class RateLimitConfig {

    @Bean
    public FilterRegistrationBean<AuthRateLimitFilter> authRateLimitFilterRegistration(
            AuthRateLimiter rateLimiter,
            IdentityProperties properties,
            ObjectMapper objectMapper) {
        FilterRegistrationBean<AuthRateLimitFilter> registration =
                new FilterRegistrationBean<>(new AuthRateLimitFilter(rateLimiter, properties, objectMapper));
        registration.addUrlPatterns("/api/v1/auth/login", "/api/v1/auth/otp/request", "/api/v1/auth/otp/verify",
                "/api/v1/auth/password-reset/request", "/api/v1/auth/password-reset/confirm");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 10);
        return registration;
    }
}
