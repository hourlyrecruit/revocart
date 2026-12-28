package com.revocart.supportnotification.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Request to create a notification for a user.")
public record CreateNotificationRequest(
        @Schema(description = "User ID that receives the notification.")
        UUID userId,
        @Schema(description = "Notification type key, such as ORDER_UPDATED.")
        String type,
        @Schema(description = "Notification title.")
        String title,
        @Schema(description = "Notification message body.")
        String message,
        @Schema(description = "Optional related entity type, such as ORDER.")
        String relatedEntityType,
        @Schema(description = "Optional related entity ID.")
        UUID relatedEntityId,
        @Schema(description = "Optional recipient email address.")
        String recipientEmail,
        @Schema(description = "Optional recipient mobile number for SMS.")
        String recipientMobile,
        @Schema(description = "Optional flag. True sends the notification regardless of user preferences.")
        Boolean critical) {

    public CreateNotificationRequest(UUID userId, String type, String title, String message,
                                    String relatedEntityType, UUID relatedEntityId) {
        this(userId, type, title, message, relatedEntityType, relatedEntityId, null, null, null);
    }

    public CreateNotificationRequest(UUID userId, String type, String title, String message,
                                    String relatedEntityType, UUID relatedEntityId,
                                    String recipientEmail, String recipientMobile) {
        this(userId, type, title, message, relatedEntityType, relatedEntityId, recipientEmail, recipientMobile, null);
    }
}
