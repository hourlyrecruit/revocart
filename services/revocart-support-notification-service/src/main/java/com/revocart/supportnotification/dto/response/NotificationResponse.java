package com.revocart.supportnotification.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Created notification.")
public record NotificationResponse(
        @Schema(description = "Notification ID.")
        UUID id,
        @Schema(description = "Recipient user ID.")
        UUID userId,
        @Schema(description = "Notification type.")
        String type,
        @Schema(description = "Notification title.")
        String title,
        @Schema(description = "Notification message body.")
        String message,
        @Schema(description = "Related entity type.")
        String relatedEntityType,
        @Schema(description = "Related entity ID.")
        UUID relatedEntityId,
        @Schema(description = "True if the notification request was accepted.")
        boolean accepted,
        @Schema(description = "Creation time.")
        Instant createdAt) {
}
