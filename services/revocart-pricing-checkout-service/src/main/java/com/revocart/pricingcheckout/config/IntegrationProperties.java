package com.revocart.pricingcheckout.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "revocart.integrations")
public record IntegrationProperties(String catalogBaseUrl, String inventoryBaseUrl,
                                    String ordersBaseUrl, String paymentsBaseUrl,
                                    long connectTimeoutMs, long readTimeoutMs,
                                    int reservationTtlSeconds) {}
