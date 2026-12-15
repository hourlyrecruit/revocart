package com.revocart.gateway.ratelimit;

import reactor.core.publisher.Mono;

import java.time.Duration;

public interface EdgeRateLimiter {

    Mono<RateLimitResult> check(String key, int limit, Duration window);
}
