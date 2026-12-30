package com.revocart.reporting.config;
import com.revocart.common.observability.RevocartRestClients;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Supplies the {@link RestClient.Builder} required by {@code ReportingService}.
 *
 * <p>Applies connect/read timeouts from {@code revocart.http.*} so a slow or unavailable
 * downstream service cannot hang the reporting aggregation. Retries/circuit breakers remain
 * an open decision (OD-12/OD-13).</p>
 */
@Configuration
public class RestClientConfig {

    @Bean
    public RestClient.Builder restClientBuilder(
            @Value("${revocart.http.connect-timeout-ms:3000}") int connectTimeoutMs,
            @Value("${revocart.http.read-timeout-ms:8000}") int readTimeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeoutMs);
        factory.setReadTimeout(readTimeoutMs);
        return RevocartRestClients.builder().requestFactory(factory);
    }
}