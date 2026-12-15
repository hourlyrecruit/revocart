package com.revocart.gateway.exception;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.support.NotFoundException;
import org.springframework.cloud.gateway.support.TimeoutException;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.net.ConnectException;

import static org.assertj.core.api.Assertions.assertThat;

class GatewayErrorWebExceptionHandlerTest {

    private final GatewayErrorWebExceptionHandler handler =
            new GatewayErrorWebExceptionHandler(new GatewayErrorWriter(new ObjectMapper()));

    @Test
    void notFoundExceptionMapsTo503ServiceUnavailable() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/products"));
        handler.handle(exchange, NotFoundException.create(true, "No instance")).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(exchange.getResponse().getBodyAsString().block()).contains("SERVICE_UNAVAILABLE");
    }

    @Test
    void timeoutExceptionMapsTo504GatewayTimeout() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/orders"));
        handler.handle(exchange, new TimeoutException("Downstream timed out")).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.GATEWAY_TIMEOUT);
        assertThat(exchange.getResponse().getBodyAsString().block()).contains("GATEWAY_TIMEOUT");
    }

    @Test
    void connectExceptionMapsTo503WithoutLeakingInternalHost() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/payments"));
        handler.handle(exchange, new RuntimeException(new ConnectException("10.0.4.12:8087 refused"))).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        String body = exchange.getResponse().getBodyAsString().block();
        assertThat(body).contains("DOWNSTREAM_CONNECTION_FAILED").doesNotContain("10.0.4.12");
    }

    @Test
    void responseStatusExceptionPreservesStatus() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/unknown"));
        handler.handle(exchange, new ResponseStatusException(HttpStatus.NOT_FOUND, "No route matched")).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(exchange.getResponse().getBodyAsString().block()).contains("GATEWAY_NOT_FOUND");
    }
}
