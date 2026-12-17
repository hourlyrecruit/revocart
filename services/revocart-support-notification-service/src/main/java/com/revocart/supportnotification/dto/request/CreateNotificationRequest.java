package com.revocart.supportnotification.dto.request;

import java.util.UUID;

public record CreateNotificationRequest(UUID userId, String type, String title, String message,
                                        String relatedEntityType, UUID relatedEntityId,
                                        String recipientEmail, String recipientMobile,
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