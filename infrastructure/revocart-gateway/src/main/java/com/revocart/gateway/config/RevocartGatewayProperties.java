package com.revocart.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@Configuration
@ConfigurationProperties(prefix = "revocart.gateway")
public class RevocartGatewayProperties {

    private final Security security = new Security();
    private final RateLimit rateLimit = new RateLimit();

    public Security getSecurity() {
        return security;
    }

    public RateLimit getRateLimit() {
        return rateLimit;
    }

    public static class Security {
        private List<String> allowedOriginPatterns = new ArrayList<>(List.of("http://localhost:*"));
        private List<String> strippedClientHeaders = new ArrayList<>(List.of(
                "X-User-Id",
                "X-User-Roles",
                "X-User-Permissions",
                "X-Staff-Id",
                "X-Internal-Token"
        ));

        public List<String> getAllowedOriginPatterns() {
            return allowedOriginPatterns;
        }

        public void setAllowedOriginPatterns(List<String> allowedOriginPatterns) {
            this.allowedOriginPatterns = allowedOriginPatterns;
        }

        public List<String> getStrippedClientHeaders() {
            return strippedClientHeaders;
        }

        public void setStrippedClientHeaders(List<String> strippedClientHeaders) {
            this.strippedClientHeaders = strippedClientHeaders;
        }
    }

    public static class RateLimit {
        private boolean enabled = true;
        private String provider = "auto";
        private int defaultRequestsPerWindow = 120;
        private Duration defaultWindow = Duration.ofMinutes(1);
        private List<EndpointPolicy> sensitivePolicies = new ArrayList<>();

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getProvider() {
            return provider;
        }

        public void setProvider(String provider) {
            this.provider = provider;
        }

        public int getDefaultRequestsPerWindow() {
            return defaultRequestsPerWindow;
        }

        public void setDefaultRequestsPerWindow(int defaultRequestsPerWindow) {
            this.defaultRequestsPerWindow = defaultRequestsPerWindow;
        }

        public Duration getDefaultWindow() {
            return defaultWindow;
        }

        public void setDefaultWindow(Duration defaultWindow) {
            this.defaultWindow = defaultWindow;
        }

        public List<EndpointPolicy> getSensitivePolicies() {
            return sensitivePolicies;
        }

        public void setSensitivePolicies(List<EndpointPolicy> sensitivePolicies) {
            this.sensitivePolicies = sensitivePolicies;
        }
    }

    public static class EndpointPolicy {
        private String id;
        private String pathPattern;
        private int requestsPerWindow = 10;
        private Duration window = Duration.ofMinutes(1);

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getPathPattern() {
            return pathPattern;
        }

        public void setPathPattern(String pathPattern) {
            this.pathPattern = pathPattern;
        }

        public int getRequestsPerWindow() {
            return requestsPerWindow;
        }

        public void setRequestsPerWindow(int requestsPerWindow) {
            this.requestsPerWindow = requestsPerWindow;
        }

        public Duration getWindow() {
            return window;
        }

        public void setWindow(Duration window) {
            this.window = window;
        }
    }
}
