package com.revocart.orderfulfillment.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.annotation.Validated;

@Configuration
@ConfigurationProperties(prefix = "revocart.orderfulfillment")
@Validated
public class OrderFulfillmentProperties {

    @Valid
    private final Outbox outbox = new Outbox();

    public Outbox getOutbox() {
        return outbox;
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

        public boolean isRelayEnabled() { return relayEnabled; }
        public void setRelayEnabled(boolean relayEnabled) { this.relayEnabled = relayEnabled; }
        public long getPollIntervalMs() { return pollIntervalMs; }
        public void setPollIntervalMs(long pollIntervalMs) { this.pollIntervalMs = pollIntervalMs; }
        public int getBatchSize() { return batchSize; }
        public void setBatchSize(int batchSize) { this.batchSize = batchSize; }
        public long getInitialRetryDelayMs() { return initialRetryDelayMs; }
        public void setInitialRetryDelayMs(long v) { this.initialRetryDelayMs = v; }
        public double getBackoffMultiplier() { return backoffMultiplier; }
        public void setBackoffMultiplier(double v) { this.backoffMultiplier = v; }
        public long getMaxRetryDelayMs() { return maxRetryDelayMs; }
        public void setMaxRetryDelayMs(long v) { this.maxRetryDelayMs = v; }
        public double getRetryJitter() { return retryJitter; }
        public void setRetryJitter(double v) { this.retryJitter = v; }
        public int getMaxAttempts() { return maxAttempts; }
        public void setMaxAttempts(int v) { this.maxAttempts = v; }
        public long getClaimTimeoutMs() { return claimTimeoutMs; }
        public void setClaimTimeoutMs(long v) { this.claimTimeoutMs = v; }

        @AssertTrue(message = "maxRetryDelayMs must be >= initialRetryDelayMs")
        public boolean isRetryDelayRangeValid() { return maxRetryDelayMs >= initialRetryDelayMs; }
        @AssertTrue(message = "claimTimeoutMs must cover worst-case batch publishing time")
        public boolean isClaimTimeoutSafe() { return claimTimeoutMs >= ((long) batchSize * 3000L) + 30000L; }
    }
}