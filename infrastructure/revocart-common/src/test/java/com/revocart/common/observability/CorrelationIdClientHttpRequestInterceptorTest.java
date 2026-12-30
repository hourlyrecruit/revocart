package com.revocart.common.observability;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.mock.http.client.MockClientHttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

class CorrelationIdClientHttpRequestInterceptorTest {

    private final CorrelationIdClientHttpRequestInterceptor interceptor =
            new CorrelationIdClientHttpRequestInterceptor();

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void addsCorrelationIdHeaderWhenPresentInMdc() throws Exception {
        MDC.put(RevocartRestClients.MDC_KEY, "corr-123");
        MockClientHttpRequest request = new MockClientHttpRequest(HttpMethod.GET, "http://example.test/internal");
        ClientHttpRequestExecution execution = (req, body) -> new MockClientHttpResponse(new byte[0], 200);

        interceptor.intercept(request, new byte[0], execution);

        assertThat(request.getHeaders().getFirst(RevocartRestClients.HEADER_NAME)).isEqualTo("corr-123");
    }

    @Test
    void doesNotAddHeaderWhenMdcIsEmpty() throws Exception {
        MockClientHttpRequest request = new MockClientHttpRequest(HttpMethod.GET, "http://example.test/internal");
        ClientHttpRequestExecution execution = (req, body) -> new MockClientHttpResponse(new byte[0], 200);

        interceptor.intercept(request, new byte[0], execution);

        assertThat(request.getHeaders().getFirst(RevocartRestClients.HEADER_NAME)).isNull();
    }
}