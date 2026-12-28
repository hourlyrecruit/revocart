package com.revocart.identity.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Configuration
@ConfigurationProperties(prefix = "revocart.identity")
@Validated
public class IdentityProperties {

    private final Jwt jwt = new Jwt();
    private final Otp otp = new Otp();
    @Valid
    private final Outbox outbox = new Outbox();

    @Valid
    private final Kafka kafka = new Kafka();
    private final RateLimit rateLimit = new RateLimit();

    public Jwt getJwt() {
        return jwt;
    }

    public Otp getOtp() {
        return otp;
    }

    public Outbox getOutbox() {
        return outbox;
    }

    public Kafka getKafka() {
        return kafka;
    }

    public RateLimit getRateLimit() {
        return rateLimit;
    }

    public static class Jwt {
        private String issuer = "https://auth.local.revocart.internal";
        private Duration accessTokenTtl = Duration.ofMinutes(15);
        private Duration refreshTokenTtl = Duration.ofDays(7);
        private String keyId = "revocart-identity-key-1";
        private String privateKeyPem;
        private String publicKeyPem;
        private boolean requireConfiguredKeys = false;

        public String getIssuer() {
            return issuer;
        }

        public void setIssuer(String issuer) {
            this.issuer = issuer;
        }

        public Duration getAccessTokenTtl() {
            return accessTokenTtl;
        }

        public void setAccessTokenTtl(Duration accessTokenTtl) {
            this.accessTokenTtl = accessTokenTtl;
        }

        public Duration getRefreshTokenTtl() {
            return refreshTokenTtl;
        }

        public void setRefreshTokenTtl(Duration refreshTokenTtl) {
            this.refreshTokenTtl = refreshTokenTtl;
        }

        public String getKeyId() {
            return keyId;
        }

        public void setKeyId(String keyId) {
            this.keyId = keyId;
        }

        public String getPrivateKeyPem() {
            return privateKeyPem;
        }

        public void setPrivateKeyPem(String privateKeyPem) {
            this.privateKeyPem = privateKeyPem;
        }

        public String getPublicKeyPem() {
            return publicKeyPem;
        }

        public void setPublicKeyPem(String publicKeyPem) {
            this.publicKeyPem = publicKeyPem;
        }

        public boolean isRequireConfiguredKeys() {
            return requireConfiguredKeys;
        }

        public void setRequireConfiguredKeys(boolean requireConfiguredKeys) {
            this.requireConfiguredKeys = requireConfiguredKeys;
        }
    }

    public static class Otp {
        private Duration ttl = Duration.ofMinutes(10);
        private int maxAttempts = 5;
        private boolean exposeCode = false;
        private Duration resendCooldown = Duration.ofSeconds(60);

        public boolean isExposeCode() {
            return exposeCode;
        }

        public void setExposeCode(boolean exposeCode) {
            this.exposeCode = exposeCode;
        }

        public Duration getTtl() {
            return ttl;
        }

        public void setTtl(Duration ttl) {
            this.ttl = ttl;
        }

        public int getMaxAttempts() {
            return maxAttempts;
        }

        public void setMaxAttempts(int maxAttempts) {
            this.maxAttempts = maxAttempts;
        }

        public Duration getResendCooldown() {
            return resendCooldown;
        }

        public void setResendCooldown(Duration resendCooldown) {
            this.resendCooldown = resendCooldown;
        }
    }

    public static class Outbox {
        private boolean relayEnabled = true;
        @Min(100)
        private long pollIntervalMs = 5000;
        @Min(1)
        @Max(1000)
        private int batchSize = 50;
        @Min(1000)
        private long initialRetryDelayMs = 5000;
        @DecimalMin("1.0")
        private double backoffMultiplier = 2.0;
        @Min(1000)
        private long maxRetryDelayMs = 300000;
        @DecimalMin("0.0")
        @DecimalMax("1.0")
        private double retryJitter = 0.2;
        @Min(1)
        @Max(100)
        private int maxAttempts = 5;
        @Min(60000)
        private long claimTimeoutMs = 300000;

        public boolean isRelayEnabled() {
            return relayEnabled;
        }

        public void setRelayEnabled(boolean relayEnabled) {
            this.relayEnabled = relayEnabled;
        }

        public long getPollIntervalMs() {
            return pollIntervalMs;
        }

        public void setPollIntervalMs(long pollIntervalMs) {
            this.pollIntervalMs = pollIntervalMs;
        }

        public int getBatchSize() {
            return batchSize;
        }

        public void setBatchSize(int batchSize) {
            this.batchSize = batchSize;
        }

        public long getInitialRetryDelayMs() {
            return initialRetryDelayMs;
        }

        public void setInitialRetryDelayMs(long initialRetryDelayMs) {
            this.initialRetryDelayMs = initialRetryDelayMs;
        }

        public double getBackoffMultiplier() {
            return backoffMultiplier;
        }

        public void setBackoffMultiplier(double backoffMultiplier) {
            this.backoffMultiplier = backoffMultiplier;
        }

        public long getMaxRetryDelayMs() {
            return maxRetryDelayMs;
        }

        public void setMaxRetryDelayMs(long maxRetryDelayMs) {
            this.maxRetryDelayMs = maxRetryDelayMs;
        }

        public double getRetryJitter() {
            return retryJitter;
        }

        public void setRetryJitter(double retryJitter) {
            this.retryJitter = retryJitter;
        }

        public int getMaxAttempts() {
            return maxAttempts;
        }

        public void setMaxAttempts(int maxAttempts) {
            this.maxAttempts = maxAttempts;
        }

        public long getClaimTimeoutMs() {
            return claimTimeoutMs;
        }

        public void setClaimTimeoutMs(long claimTimeoutMs) {
            this.claimTimeoutMs = claimTimeoutMs;
        }

        @AssertTrue(message = "maxRetryDelayMs must be greater than or equal to initialRetryDelayMs")
        public boolean isRetryDelayRangeValid() {
            return maxRetryDelayMs >= initialRetryDelayMs;
        }

        @AssertTrue(message = "claimTimeoutMs must cover worst-case batch publishing time")
        public boolean isClaimTimeoutSafe() {
            return claimTimeoutMs >= ((long) batchSize * 3000L) + 30000L;
        }
    }

    public static class RateLimit {
        private boolean enabled = true;
        private int maxRequests = 10;
        private Duration window = Duration.ofMinutes(1);

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public int getMaxRequests() {
            return maxRequests;
        }

        public void setMaxRequests(int maxRequests) {
            this.maxRequests = maxRequests;
        }

        public Duration getWindow() {
            return window;
        }

        public void setWindow(Duration window) {
            this.window = window;
        }
    }

    public static class Kafka {
        private boolean consumerEnabled = true;
        @Min(1)
        @Max(16)
        private int consumerConcurrency = 1;
        @Min(1)
        @Max(10)
        private int retryMaxAttempts = 3;
        @Min(100)
        private long retryInitialIntervalMs = 1000;
        @DecimalMin("1.0")
        private double retryMultiplier = 2.0;
        @Min(100)
        private long retryMaxIntervalMs = 10000;
        @Min(0)
        private long retryJitterMs = 250;
        private String dltTopic = "revocart.identity.staff-offboarded.DLT";
        @Min(1000)
        private long dltPublishTimeoutMs = 5000;

        public boolean isConsumerEnabled() {
            return consumerEnabled;
        }

        public void setConsumerEnabled(boolean consumerEnabled) {
            this.consumerEnabled = consumerEnabled;
        }

        public int getConsumerConcurrency() {
            return consumerConcurrency;
        }

        public void setConsumerConcurrency(int consumerConcurrency) {
            this.consumerConcurrency = consumerConcurrency;
        }

        public int getRetryMaxAttempts() {
            return retryMaxAttempts;
        }

        public void setRetryMaxAttempts(int retryMaxAttempts) {
            this.retryMaxAttempts = retryMaxAttempts;
        }

        public long getRetryInitialIntervalMs() {
            return retryInitialIntervalMs;
        }

        public void setRetryInitialIntervalMs(long retryInitialIntervalMs) {
            this.retryInitialIntervalMs = retryInitialIntervalMs;
        }

        public double getRetryMultiplier() {
            return retryMultiplier;
        }

        public void setRetryMultiplier(double retryMultiplier) {
            this.retryMultiplier = retryMultiplier;
        }

        public long getRetryMaxIntervalMs() {
            return retryMaxIntervalMs;
        }

        public void setRetryMaxIntervalMs(long retryMaxIntervalMs) {
            this.retryMaxIntervalMs = retryMaxIntervalMs;
        }

        public long getRetryJitterMs() {
            return retryJitterMs;
        }

        public void setRetryJitterMs(long retryJitterMs) {
            this.retryJitterMs = retryJitterMs;
        }

        public String getDltTopic() {
            return dltTopic;
        }

        public void setDltTopic(String dltTopic) {
            this.dltTopic = dltTopic;
        }

        public long getDltPublishTimeoutMs() {
            return dltPublishTimeoutMs;
        }

        public void setDltPublishTimeoutMs(long dltPublishTimeoutMs) {
            this.dltPublishTimeoutMs = dltPublishTimeoutMs;
        }

        @AssertTrue(message = "retryMaxIntervalMs must be greater than or equal to retryInitialIntervalMs")
        public boolean isRetryIntervalRangeValid() {
            return retryMaxIntervalMs >= retryInitialIntervalMs;
        }
    }
}
