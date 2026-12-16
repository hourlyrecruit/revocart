package com.revocart.operations.client;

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
            @Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken) {
        this.client = RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("X-Internal-Token", internalToken)
                .build();
    }

    public void notifyUser(UUID userId, String type, String title, String message,
                           String relatedEntityType, UUID relatedEntityId) {
        if (userId == null) {
            return;
        }
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("userId", userId.toString());
            payload.put("type", type);
            payload.put("title", title);
            payload.put("message", message);
            payload.put("relatedEntityType", relatedEntityType);
            payload.put("relatedEntityId", relatedEntityId == null ? null : relatedEntityId.toString());
            client.post()
                    .uri("/internal/v1/notifications")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RuntimeException ex) {
            log.warn("Notification delivery failed for user={} type={}: {}", userId, type, ex.getClass().getSimpleName());
        }
    }
}
