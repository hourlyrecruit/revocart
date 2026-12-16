package com.revocart.supportnotification.dto.request;

import java.util.UUID;

public record CreateNotificationRequest(UUID userId, String type, String title, String message,
                                        String relatedEntityType, UUID relatedEntityId) {
}
