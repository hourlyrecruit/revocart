package com.revocart.orderfulfillment.client;

import com.revocart.orderfulfillment.event.producer.OutboxService;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Component
public class NotificationInternalClient {

    private final OutboxService outboxService;

    public NotificationInternalClient(OutboxService outboxService) {
        this.outboxService = outboxService;
    }

    public void notifyUser(UUID userId, String type, String title, String message,
                           String relatedEntityType, UUID relatedEntityId) {
        if (userId == null) {
            return;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("userId", userId.toString());
        payload.put("type", type);
        payload.put("title", title);
        payload.put("message", message);
        payload.put("relatedEntityType", relatedEntityType);
        payload.put("relatedEntityId", relatedEntityId == null ? null : relatedEntityId.toString());
        payload.put("recipientEmail", null);
        payload.put("recipientMobile", null);
        payload.put("critical", false);
        outboxService.enqueue(OutboxService.TOPIC_NOTIFICATIONS, "NotificationRequested",
                userId.toString(), payload);
    }
}