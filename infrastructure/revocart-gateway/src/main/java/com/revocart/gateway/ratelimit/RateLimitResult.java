package com.revocart.gateway.ratelimit;

public record RateLimitResult(
        boolean allowed,
        int limit,
        int remaining,
        long retryAfterSeconds
) {
}
