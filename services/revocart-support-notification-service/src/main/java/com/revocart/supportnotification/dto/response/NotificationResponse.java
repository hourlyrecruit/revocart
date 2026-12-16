package com.revocart.supportnotification.dto.response;

import java.time.Instant;
import java.util.UUID;

public record NotificationResponse(UUID id, UUID userId, String type, String title, String message,
                                   String relatedEntityType, UUID relatedEntityId, boolean accepted,
                                   Instant createdAt) {
}
