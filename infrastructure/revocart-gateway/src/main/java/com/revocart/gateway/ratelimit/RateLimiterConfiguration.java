package com.revocart.gateway.ratelimit;

import com.revocart.gateway.config.RevocartGatewayProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;

@Configuration
public class RateLimiterConfiguration {

    @Bean
    public EdgeRateLimiter edgeRateLimiter(RevocartGatewayProperties properties,
                                           ObjectProvider<ReactiveStringRedisTemplate> redisTemplateProvider) {
        InMemoryEdgeRateLimiter inMemory = new InMemoryEdgeRateLimiter();
        String provider = properties.getRateLimit().getProvider();

        if ("in-memory".equalsIgnoreCase(provider)) {
            return inMemory;
        }

        ReactiveStringRedisTemplate redisTemplate = redisTemplateProvider.getIfAvailable();
        if (redisTemplate != null && ("redis".equalsIgnoreCase(provider) || "auto".equalsIgnoreCase(provider))) {
            return new RedisEdgeRateLimiter(redisTemplate, inMemory);
        }
        return inMemory;
    }
}
