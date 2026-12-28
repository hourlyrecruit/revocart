package com.revocart.supportnotification.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;
import java.util.UUID;

@Schema(description = "Request to dispatch a notification through enabled channels.")
public record DispatchRequest(
        @Schema(description = "Event category used to select templates and preferences.")
        String eventCategory,
        @Schema(description = "Notification type key.")
        String notificationType,
        @Schema(description = "True sends to all enabled channels regardless of preferences.")
        boolean critical,
        @Schema(description = "User ID that receives the notification.")
        UUID userId,
        @Schema(description = "Optional admin ID for admin operational notifications.")
        UUID adminId,
        @Schema(description = "Preference principal type. Defaults to BUYER when null.")
        String principalType,
        @Schema(description = "Optional dedupe key. Repeated requests with the same key return existing deliveries.")
        String dedupeKey,
        @Schema(description = "Notification title.")
        String title,
        @Schema(description = "Notification message body.")
        String message,
        @Schema(description = "Optional variables for template rendering.")
        Map<String, Object> variables,
        @Schema(description = "Optional related entity type.")
        String relatedEntityType,
        @Schema(description = "Optional related entity ID.")
        UUID relatedEntityId,
        @Schema(description = "Optional recipient email address.")
        String recipientEmail,
        @Schema(description = "Optional recipient mobile number for SMS.")
        String recipientMobile) {
}
