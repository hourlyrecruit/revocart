package com.revocart.supportnotification.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.annotation.Validated;

@Configuration
@ConfigurationProperties(prefix = "revocart.supportnotification")
@Validated
public class SupportNotificationProperties {

    @Valid
    private final Kafka kafka = new Kafka();

    public Kafka getKafka() {
        return kafka;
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
        private String dltTopic = "revocart.notifications.DLT";
        @Min(1000)
        private long dltPublishTimeoutMs = 5000;

        public boolean isConsumerEnabled() { return consumerEnabled; }
        public void setConsumerEnabled(boolean consumerEnabled) { this.consumerEnabled = consumerEnabled; }
        public int getConsumerConcurrency() { return consumerConcurrency; }
        public void setConsumerConcurrency(int consumerConcurrency) { this.consumerConcurrency = consumerConcurrency; }
        public int getRetryMaxAttempts() { return retryMaxAttempts; }
        public void setRetryMaxAttempts(int retryMaxAttempts) { this.retryMaxAttempts = retryMaxAttempts; }
        public long getRetryInitialIntervalMs() { return retryInitialIntervalMs; }
        public void setRetryInitialIntervalMs(long retryInitialIntervalMs) { this.retryInitialIntervalMs = retryInitialIntervalMs; }
        public double getRetryMultiplier() { return retryMultiplier; }
        public void setRetryMultiplier(double retryMultiplier) { this.retryMultiplier = retryMultiplier; }
        public long getRetryMaxIntervalMs() { return retryMaxIntervalMs; }
        public void setRetryMaxIntervalMs(long retryMaxIntervalMs) { this.retryMaxIntervalMs = retryMaxIntervalMs; }
        public long getRetryJitterMs() { return retryJitterMs; }
        public void setRetryJitterMs(long retryJitterMs) { this.retryJitterMs = retryJitterMs; }
        public String getDltTopic() { return dltTopic; }
        public void setDltTopic(String dltTopic) { this.dltTopic = dltTopic; }
        public long getDltPublishTimeoutMs() { return dltPublishTimeoutMs; }
        public void setDltPublishTimeoutMs(long dltPublishTimeoutMs) { this.dltPublishTimeoutMs = dltPublishTimeoutMs; }

        @AssertTrue(message = "retryMaxIntervalMs must be >= retryInitialIntervalMs")
        public boolean isRetryIntervalRangeValid() { return retryMaxIntervalMs >= retryInitialIntervalMs; }
    }
}