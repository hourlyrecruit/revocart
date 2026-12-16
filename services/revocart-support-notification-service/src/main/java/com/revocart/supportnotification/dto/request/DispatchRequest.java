package com.revocart.supportnotification.dto.request;

import java.util.Map;
import java.util.UUID;

public record DispatchRequest(String eventCategory, String notificationType, boolean critical,
                              UUID userId, UUID adminId, String principalType, String dedupeKey,
                              String title, String message, Map<String, Object> variables,
                              String relatedEntityType, UUID relatedEntityId, String recipientEmail,
                              String recipientMobile) {
}
