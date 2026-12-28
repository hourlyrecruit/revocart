package com.revocart.supportnotification.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Notification template details.")
public record TemplateResponse(
        @Schema(description = "Template ID.")
        UUID id,
        @Schema(description = "Template key.")
        String templateKey,
        @Schema(description = "Template display name.")
        String name,
        @Schema(description = "Delivery channel: EMAIL, SMS or IN_APP.")
        String channel,
        @Schema(description = "Event category key.")
        String eventCategory,
        @Schema(description = "Subject template.")
        String subjectTemplate,
        @Schema(description = "Message body template.")
        String bodyTemplate,
        @Schema(description = "True if notifications from this template are critical.")
        boolean critical,
        @Schema(description = "True when the template is active.")
        boolean active,
        @Schema(description = "Current template version.")
        int currentVersion,
        @Schema(description = "Creation time.")
        Instant createdAt,
        @Schema(description = "Last update time.")
        Instant updatedAt) {
}
