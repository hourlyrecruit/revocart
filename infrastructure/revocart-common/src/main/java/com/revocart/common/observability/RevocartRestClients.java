package com.revocart.common.observability;

import org.springframework.web.client.RestClient;

public final class RevocartRestClients {

    public static final String HEADER_NAME = "X-Correlation-Id";
    public static final String MDC_KEY = "correlationId";

    private RevocartRestClients() {
    }

    public static RestClient.Builder builder() {
        return RestClient.builder().requestInterceptor(new CorrelationIdClientHttpRequestInterceptor());
    }
}