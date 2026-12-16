package com.revocart.reporting.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/**
 * Supplies the {@link RestClient.Builder} required by {@code ReportingService}.
 *
 * <p>The reporting module builds one client per owning-service statistics endpoint. An explicit
 * builder bean keeps startup wiring deterministic with the current Spring Boot modular starter set;
 * it does not configure timeouts, retries, or circuit breakers, which remain an open technical
 * decision (OD-13).</p>
 */
@Configuration
public class RestClientConfig {

    @Bean
    public RestClient.Builder restClientBuilder() {
        return RestClient.builder();
    }
}
