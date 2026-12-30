package com.revocart.identity.client;
import com.revocart.common.observability.RevocartRestClients;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Component
public class NotificationInternalClient {

    private static final Logger log = LoggerFactory.getLogger(NotificationInternalClient.class);

    private final RestClient client;

    public NotificationInternalClient(
            @Value("${revocart.services.notification-url:http://localhost:8089}") String baseUrl,
            @Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken,
            @Value("${revocart.http.connect-timeout-ms:3000}") int connectTimeoutMs,
            @Value("${revocart.http.read-timeout-ms:8000}") int readTimeoutMs) {
        org.springframework.http.client.SimpleClientHttpRequestFactory factory =
                new org.springframework.http.client.SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeoutMs);
        factory.setReadTimeout(readTimeoutMs);
        this.client = RevocartRestClients.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .defaultHeader("X-Internal-Token", internalToken)
                .build();
    }

    public void sendOtp(UUID userId, String target, String channel, String purpose, String otpCode, long ttlMinutes) {
        if (userId == null || target == null || target.isBlank()) {
            return;
        }
        try {
            boolean sms = "SMS".equalsIgnoreCase(channel) || !target.contains("@");
            boolean registration = "REGISTRATION".equalsIgnoreCase(purpose);
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("userId", userId.toString());
            payload.put("type", registration ? "OTP_VERIFICATION" : "OTP_REQUEST");
            payload.put("title", registration ? "Verify your RevoCart account" : "Your RevoCart code");
            payload.put("message", "Your code is " + otpCode + ". It expires in " + Math.max(1, ttlMinutes) + " minutes.");
            payload.put("relatedEntityType", "USER");
            if (sms) {
                payload.put("recipientMobile", target);
            } else {
                payload.put("recipientEmail", target);
            }
            payload.put("critical", true);
            client.post()
                    .uri("/internal/v1/notifications")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RuntimeException ex) {
            log.warn("OTP delivery failed for {}: {}", target, ex.getClass().getSimpleName());
        }
    }

    public void sendPasswordResetOtp(UUID userId, String email, String otpCode) {
        if (email == null || email.isBlank()) {
            return;
        }
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("userId", userId == null ? null : userId.toString());
            payload.put("type", "PASSWORD_RESET");
            payload.put("title", "Password reset code");
            payload.put("message", "Your password reset code is " + otpCode + ". It expires in 15 minutes.");
            payload.put("relatedEntityType", "USER");
            payload.put("recipientEmail", email);
            payload.put("critical", true);
            client.post()
                    .uri("/internal/v1/notifications")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RuntimeException ex) {
            log.warn("Password reset OTP delivery failed for {}: {}", email, ex.getClass().getSimpleName());
        }
    }
}