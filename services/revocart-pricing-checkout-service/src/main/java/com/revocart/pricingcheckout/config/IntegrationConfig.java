package com.revocart.pricingcheckout.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

@Configuration
@EnableConfigurationProperties(IntegrationProperties.class)
public class IntegrationConfig {
    @Bean
    RestClient peerRestClient(IntegrationProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(Math.max(100, properties.connectTimeoutMs())));
        factory.setReadTimeout(Duration.ofMillis(Math.max(100, properties.readTimeoutMs())));
        return RestClient.builder().requestFactory(factory).build();
    }
}
