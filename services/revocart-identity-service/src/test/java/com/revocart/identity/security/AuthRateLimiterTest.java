package com.revocart.identity.security;

import com.revocart.identity.config.IdentityProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class AuthRateLimiterTest {

    @Mock
    private ObjectProvider<StringRedisTemplate> redisTemplateProvider;

    private IdentityProperties properties;
    private AuthRateLimiter rateLimiter;

    @BeforeEach
    void setUp() {
        properties = new IdentityProperties();
        properties.getRateLimit().setMaxRequests(2);
        properties.getRateLimit().setWindow(Duration.ofMinutes(1));
        rateLimiter = new AuthRateLimiter(properties, redisTemplateProvider);
    }

    @Test
    void allowsRequestsUpToTheLimitAndBlocksTheNext() {
        assertThat(rateLimiter.reserve("login", "203.0.113.10").allowed()).isTrue();
        assertThat(rateLimiter.reserve("login", "203.0.113.10").allowed()).isTrue();

        AuthRateLimiter.Decision blocked = rateLimiter.reserve("login", "203.0.113.10");

        assertThat(blocked.allowed()).isFalse();
        assertThat(blocked.retryAfterSeconds()).isPositive();
    }

    @Test
    void countsEachClientAndScopeSeparately() {
        assertThat(rateLimiter.reserve("login", "203.0.113.10").allowed()).isTrue();
        assertThat(rateLimiter.reserve("login", "203.0.113.10").allowed()).isTrue();

        assertThat(rateLimiter.reserve("login", "198.51.100.7").allowed()).isTrue();
        assertThat(rateLimiter.reserve("otp", "203.0.113.10").allowed()).isTrue();
    }

    @Test
    void windowRollsOverAfterExpiry() throws InterruptedException {
        properties.getRateLimit().setWindow(Duration.ofMillis(200));

        assertThat(rateLimiter.reserve("login", "203.0.113.10").allowed()).isTrue();
        assertThat(rateLimiter.reserve("login", "203.0.113.10").allowed()).isTrue();
        assertThat(rateLimiter.reserve("login", "203.0.113.10").allowed()).isFalse();

        Thread.sleep(350);

        assertThat(rateLimiter.reserve("login", "203.0.113.10").allowed()).isTrue();
    }
}
