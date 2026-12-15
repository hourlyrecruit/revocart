package com.revocart.gateway.filter;

import com.revocart.gateway.config.CorrelationIdWebFilter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.concurrent.TimeUnit;

/**
 * Records downstream route execution latency and non-PII access logs for every routed request.
 */
@Component
public class GatewayObservabilityGlobalFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(GatewayObservabilityGlobalFilter.class);

    private final MeterRegistry meterRegistry;

    public GatewayObservabilityGlobalFilter(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE - 10;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        long startNanos = System.nanoTime();

        return chain.filter(exchange).doFinally(signalType -> {
            long durationNanos = System.nanoTime() - startNanos;
            Route route = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR);
            String routeId = route != null ? route.getId() : "unmatched";
            String method = exchange.getRequest().getMethod().name();
            int statusCode = exchange.getResponse().getStatusCode() != null
                    ? exchange.getResponse().getStatusCode().value()
                    : 500;
            String correlationId = CorrelationIdWebFilter.resolveCorrelationId(exchange);

            Timer.builder("revocart.gateway.route.duration")
                    .tag("route", routeId)
                    .tag("method", method)
                    .tag("status", String.valueOf(statusCode))
                    .register(meterRegistry)
                    .record(durationNanos, TimeUnit.NANOSECONDS);

            log.info("Gateway routed request: method={} path={} route={} status={} durationMs={} correlationId={}",
                    method,
                    exchange.getRequest().getPath().value(),
                    routeId,
                    statusCode,
                    TimeUnit.NANOSECONDS.toMillis(durationNanos),
                    correlationId);
        });
    }
}
